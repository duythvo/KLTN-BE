package fit.iuh.evaluation.archive;

import fit.iuh.evaluation.entity.EmulationDossier;
import fit.iuh.evaluation.entity.enums.EmulationDossierStatus;
import fit.iuh.evaluation.policy.EvaluationAccessPolicy;
import fit.iuh.evaluation.repository.EmulationDossierRepository;
import fit.iuh.evaluation.repository.PersonalEvaluationRepository;
import fit.iuh.evaluation.service.impl.EmulationDossierServiceImpl;
import fit.iuh.evaluation.storage.EvaluationFileStorage;
import fit.iuh.evaluation.template.EesDocumentRenderer;
import fit.iuh.innovation.dto.request.form.SourceContext;
import fit.iuh.innovation.service.form.marker.MarkerDocumentService;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.signature.SignatureStore;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;

/**
 * Bộ hồ sơ đơn vị đã nộp (C2): lúc Ký nộp chỉ chốt dữ liệu của từng tài liệu (vài KB, một request); file Word tạo khi có
 * người mở lần đầu rồi lưu lại. Không tạo hàng loạt file trên server hay trình duyệt.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DossierSnapshotService {
    /** Đã ký nộp (kể cả Hội đồng trường từ chối — vẫn là hồ sơ đã nộp). */
    private static final Set<EmulationDossierStatus> FINAL = EnumSet.of(EmulationDossierStatus.SUBMITTED,
            EmulationDossierStatus.PENDING_COUNCIL_EXCEPTION, EmulationDossierStatus.COUNCIL_APPROVED, EmulationDossierStatus.RETURNED);
    private static final String ASSET = "asset:";
    private static final com.fasterxml.jackson.databind.ObjectMapper JSON = new com.fasterxml.jackson.databind.ObjectMapper()
            .configure(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
    /** Tối đa 2 file được tạo cùng lúc trên server (1 GiB RAM, 5 kết nối DB). */
    private static final Semaphore RENDER_SLOTS = new Semaphore(2, true);

    private final DossierSnapshotRepository snapshots;
    private final EmulationDossierRepository dossiers;
    private final PersonalEvaluationRepository evaluations;
    private final EvaluationAccessPolicy access;
    private final EesDocumentRenderer renderer;
    private final MarkerDocumentService documents;
    private final EvaluationFileStorage files;
    private final org.springframework.transaction.PlatformTransactionManager transactionManager;

    private final Map<String, Object> locks = new ConcurrentHashMap<>();

    /**
     * Một tài liệu trang gửi lên. kind FORM: code = mã chức năng (MAU_01, MAU_03, MAU_06_CSTDCS, MAU_07_DON_VI…);
     * kind SUPPLEMENT: templateId = mẫu bổ sung. values: giá trị như khi xuất file; ảnh chữ ký dạng "asset:&lt;id&gt;".
     */
    public record Item(String archiveKey, String kind, String code, String templateId, Map<String, Object> values,
                       SourceContext context, String fileName) {}

    /** assets: id → data URL ảnh chữ ký (mỗi ảnh gửi một lần). */
    public record Request(List<Item> items, Map<String, String> assets) {}

    /** keys: mọi mã đã chốt của hồ sơ; skipped: mã chưa có mẫu V3 (trang tự điền như trước). */
    public record Result(List<String> keys, List<String> skipped) {}

    public record Document(byte[] bytes, String fileName) {}

    // ------------------------------------------------------------------ chốt dữ liệu

    @Transactional
    public Result snapshot(String dossierId, Request request) {
        long started = System.currentTimeMillis();
        EmulationDossier d = dossiers.findById(dossierId).orElseThrow(() -> new AppException(ErrorCode.EMULATION_DOSSIER_NOT_FOUND));
        access.requireDepartment(d.getDepartmentId());
        if (!FINAL.contains(d.getStatus())) throw new AppException(ErrorCode.INVALID_REQUEST, "Hồ sơ chưa nộp.");
        Set<String> done = new HashSet<>(snapshots.findKeysByDossierId(dossierId));
        done.addAll(EmulationDossierServiceImpl.archivedFiles(d).keySet()); // hồ sơ đã lưu file kiểu cũ
        Map<String, String> assets = request == null || request.assets() == null ? Map.of() : request.assets();
        List<String> skipped = new ArrayList<>();
        int saved = 0;
        for (Item item : request == null || request.items() == null ? List.<Item>of() : request.items()) {
            if (item == null || item.archiveKey() == null || !EmulationDossierServiceImpl.isDocKey(item.archiveKey()))
                throw new AppException(ErrorCode.INVALID_REQUEST, "Mã tài liệu không hợp lệ: " + (item == null ? null : item.archiveKey()));
            if (!done.add(item.archiveKey())) continue;
            SourceContext context = item.context();
            Map<String, Object> values = withAssets(item.values() == null ? Map.of() : item.values(), assets);
            EesDocumentRenderer.Target target;
            if ("SUPPLEMENT".equals(item.kind())) {
                target = renderer.supplement(item.templateId(), context);
            } else {
                if (item.code() == null || item.code().isBlank()) throw new AppException(ErrorCode.INVALID_REQUEST, "Thiếu mã biểu mẫu: " + item.archiveKey());
                target = renderer.form(item.code(), context);
                if (target != null) values = renderer.formValues(values, target.version());
            }
            if (target == null) { skipped.add(item.archiveKey()); continue; }
            var resolved = renderer.resolve(target.version(), values, context);
            try {
                snapshots.save(DossierSnapshot.builder().dossierId(dossierId).archiveKey(item.archiveKey())
                        .templateId(target.templateId()).versionId(target.version().getId())
                        .valuesJson(JSON.writeValueAsString(storedSignatures(resolved.values())))
                        .contextJson(resolved.context() == null ? null : JSON.writeValueAsString(resolved.context()))
                        .fileName(fileName(item)).build());
            } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
                throw new AppException(ErrorCode.INVALID_REQUEST, "Không chốt được dữ liệu: " + item.archiveKey());
            }
            saved++;
        }
        log.info("Chốt bộ hồ sơ {}: {} tài liệu, bỏ qua {} ({} ms).", dossierId, saved, skipped.size(), System.currentTimeMillis() - started);
        return new Result(snapshots.findKeysByDossierId(dossierId), skipped);
    }

    @Transactional(readOnly = true)
    public List<String> keys(String dossierId) {
        return dossierId == null ? List.of() : snapshots.findKeysByDossierId(dossierId);
    }

    // ------------------------------------------------------------------ lấy file

    /** File của một tài liệu đã chốt: có sẵn thì tải, chưa có thì tạo từ dữ liệu đã chốt rồi lưu lại. null = không có. */
    public Document document(String dossierId, String archiveKey) {
        var tx = new TransactionTemplate(transactionManager);
        tx.setReadOnly(true);
        DossierSnapshot snap = tx.execute(s -> {
            EmulationDossier d = dossiers.findById(dossierId).orElseThrow(() -> new AppException(ErrorCode.EMULATION_DOSSIER_NOT_FOUND));
            requireView(d, archiveKey);
            return snapshots.findByDossierIdAndArchiveKey(dossierId, archiveKey).orElse(null);
        });
        if (snap == null) return null;
        if (snap.getFileKey() != null) return new Document(read(snap.getFileKey()), snap.getFileName());

        Object lock = locks.computeIfAbsent(snap.getId(), k -> new Object());
        synchronized (lock) {
            try {
                // người khác vừa tạo xong trong lúc chờ
                var fresh = snapshots.findById(snap.getId()).orElse(snap);
                if (fresh.getFileKey() != null) return new Document(read(fresh.getFileKey()), fresh.getFileName());
                RENDER_SLOTS.acquireUninterruptibly();
                byte[] bytes;
                try {
                    bytes = documents.previewFrozen(fresh.getTemplateId(), fresh.getVersionId(), dataUrls(readValues(fresh.getValuesJson())));
                } finally {
                    RENDER_SLOTS.release();
                }
                EmulationDossier d = dossiers.findById(dossierId).orElseThrow();
                try {
                    String key = files.storeDossierDocument(bytes, d.getPeriod().getId(), d.getDepartmentId(), fresh.getFileName());
                    new TransactionTemplate(transactionManager).executeWithoutResult(s -> snapshots.findById(fresh.getId()).ifPresent(x -> {
                        x.setFileKey(key);
                        snapshots.save(x);
                    }));
                } catch (RuntimeException e) {
                    log.warn("Không lưu được file {} của hồ sơ {}: {}", archiveKey, dossierId, e.getMessage()); // vẫn trả file vừa tạo
                }
                return new Document(bytes, fresh.getFileName());
            } finally {
                locks.remove(snap.getId());
            }
        }
    }

    /** Đơn vị đó, TC-HC, Hội đồng trường; viên chức xem được tài liệu cá nhân của chính mình. */
    private void requireView(EmulationDossier d, String archiveKey) {
        try {
            access.requireDepartment(d.getDepartmentId());
        } catch (AppException denied) {
            String evaluationId = personalEvaluationId(archiveKey);
            var me = access.currentUser();
            boolean own = evaluationId != null && evaluations.findById(evaluationId).map(e -> Objects.equals(e.getUserId(), me.getId())).orElse(false);
            if (!own) throw denied;
        }
    }

    /** MAU_0102:&lt;id&gt; / MAU_03:&lt;id&gt; / MAU_06:&lt;id&gt; → id phiếu; mã khác → null. */
    static String personalEvaluationId(String archiveKey) {
        if (archiveKey == null) return null;
        for (String p : List.of("MAU_0102:", "MAU_03:", "MAU_06:")) if (archiveKey.startsWith(p)) return archiveKey.substring(p.length());
        return null;
    }

    private byte[] read(String key) {
        try (var in = files.load(key).getInputStream()) {
            return in.readAllBytes();
        } catch (java.io.IOException e) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Không đọc được file đã lưu.");
        }
    }

    // ------------------------------------------------------------------ chữ ký

    /** "asset:&lt;id&gt;" → data URL trang gửi kèm. */
    static Map<String, Object> withAssets(Map<String, Object> values, Map<String, String> assets) {
        return castMap(walk(values, v -> v.startsWith(ASSET) && assets.containsKey(v.substring(ASSET.length())) ? assets.get(v.substring(ASSET.length())) : v));
    }

    /** Ảnh chữ ký (data URL) → khoá "sig:…" trên kho (ảnh đặt tên theo nội dung: cùng chữ ký chỉ một file). */
    static Map<String, Object> storedSignatures(Map<String, Object> values) {
        return castMap(walk(values, v -> v.startsWith("data:image/") ? SignatureStore.toStored(v) : v));
    }

    /** Khoá "sig:…" → data URL để điền. */
    static Map<String, Object> dataUrls(Map<String, Object> values) {
        return castMap(walk(values, v -> v.startsWith(SignatureStore.PREFIX) ? SignatureStore.toDataUrl(v) : v));
    }

    private static Object walk(Object value, java.util.function.UnaryOperator<String> f) {
        if (value instanceof String s) return f.apply(s);
        if (value instanceof Map<?, ?> m) {
            Map<String, Object> out = new LinkedHashMap<>();
            m.forEach((k, v) -> out.put(String.valueOf(k), walk(v, f)));
            return out;
        }
        if (value instanceof List<?> l) return l.stream().map(v -> walk(v, f)).toList();
        return value;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> castMap(Object o) {
        return o instanceof Map<?, ?> m ? (Map<String, Object>) m : new LinkedHashMap<>();
    }

    private static Map<String, Object> readValues(String json) {
        try {
            return JSON.readValue(json, new com.fasterxml.jackson.core.type.TypeReference<LinkedHashMap<String, Object>>() {});
        } catch (Exception e) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Dữ liệu đã chốt bị lỗi.");
        }
    }

    private static String fileName(Item item) {
        String name = item.fileName() == null || item.fileName().isBlank() ? item.archiveKey().replace(':', '_') + ".docx" : item.fileName().trim();
        return name.length() > 200 ? name.substring(0, 200) : name;
    }
}
