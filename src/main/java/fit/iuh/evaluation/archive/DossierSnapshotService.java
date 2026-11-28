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
    private final fit.iuh.evaluation.template.EesSystemSourceProvider systemSources;

    private final Map<String, Object> locks = new ConcurrentHashMap<>();

    /**
     * Một tài liệu trang gửi lên. kind FORM: code = mã chức năng (MAU_01, MAU_03, MAU_06_CSTDCS, MAU_07_DON_VI…);
     * kind SUPPLEMENT: templateId = mẫu bổ sung. values: giá trị như khi xuất file; ảnh chữ ký dạng "asset:&lt;id&gt;".
     */
    public record Item(String archiveKey, String kind, String code, String templateId, Map<String, Object> values,
                       SourceContext context, String fileName) {}

    /** assets: id → data URL ảnh chữ ký (mỗi ảnh gửi một lần). */
    public record Request(List<Item> items, Map<String, String> assets) {}

    /** Một tài liệu không chốt được: mã, tên tài liệu, lý do kèm người cần xử lý. */
    public record Failure(String archiveKey, String document, String message) {}

    /** keys: mọi mã đã chốt của hồ sơ; skipped: mã chưa có mẫu V3 (trang tự lưu file như trước); failed: tài liệu lỗi (các tài liệu khác vẫn chốt). */
    public record Result(List<String> keys, List<String> skipped, List<Failure> failed) {}

    public record Document(byte[] bytes, String fileName) {}

    private record Pass(int saved, List<String> skipped, List<Failure> failed) {}

    // ------------------------------------------------------------------ chốt dữ liệu

    /**
     * Chốt độc lập từng tài liệu: tài liệu lỗi được bỏ qua kèm lý do, các tài liệu khác vẫn chốt; lỗi chung (hồ sơ chưa nộp,
     * sai quyền) thì báo lỗi cả request. Lỗi của một tài liệu có thể làm transaction không commit được (lỗi đi qua lớp
     * {@code @Transactional} đọc dữ liệu) — lượt có lỗi bị bỏ, chốt lại phần còn lại ở lượt sau; bình thường chỉ một lượt.
     */
    public Result snapshot(String dossierId, Request request) {
        long started = System.currentTimeMillis();
        var tx = new TransactionTemplate(transactionManager);
        Map<String, Failure> failed = new LinkedHashMap<>();
        for (int round = 1; ; round++) {
            Pass pass = tx.execute(status -> {
                Pass p = freeze(dossierId, request, failed.keySet());
                if (!p.failed().isEmpty()) status.setRollbackOnly();
                return p;
            });
            if (pass.failed().isEmpty()) {
                log.info("Chốt bộ hồ sơ {}: {} tài liệu, bỏ qua {}, lỗi {} ({} lượt, {} ms).", dossierId, pass.saved(),
                        pass.skipped().size(), failed.size(), round, System.currentTimeMillis() - started);
                List<String> keys = new TransactionTemplate(transactionManager).execute(s -> snapshots.findKeysByDossierId(dossierId));
                return new Result(keys, pass.skipped(), List.copyOf(failed.values()));
            }
            pass.failed().forEach(f -> failed.put(f.archiveKey(), f));
            // dữ liệu đổi ngay giữa các lượt (rất hiếm): không lặp mãi
            if (round >= 3) throw new AppException(ErrorCode.INVALID_REQUEST, "Chưa chốt được bộ hồ sơ — thử lại sau ít phút.");
        }
    }

    /** Một lượt chốt trong transaction của người gọi; exclude: tài liệu đã lỗi ở lượt trước. */
    private Pass freeze(String dossierId, Request request, Set<String> exclude) {
        EmulationDossier d = dossiers.findById(dossierId).orElseThrow(() -> new AppException(ErrorCode.EMULATION_DOSSIER_NOT_FOUND));
        access.requireDepartment(d.getDepartmentId());
        if (!FINAL.contains(d.getStatus())) throw new AppException(ErrorCode.INVALID_REQUEST, "Hồ sơ chưa nộp.");
        Set<String> done = new HashSet<>(snapshots.findKeysByDossierId(dossierId));
        done.addAll(EmulationDossierServiceImpl.archivedFiles(d).keySet()); // hồ sơ đã lưu file kiểu cũ
        Map<String, String> assets = request == null || request.assets() == null ? Map.of() : request.assets();
        List<String> skipped = new ArrayList<>();
        List<Failure> failures = new ArrayList<>();
        int saved = 0;
        try (var memo = SnapshotMemo.open()) {
            systemSources.preload(d.getPeriod().getId(), d.getDepartmentId());
            for (Item item : request == null || request.items() == null ? List.<Item>of() : request.items()) {
                if (item == null || item.archiveKey() == null || !EmulationDossierServiceImpl.isDocKey(item.archiveKey()))
                    throw new AppException(ErrorCode.INVALID_REQUEST, "Mã tài liệu không hợp lệ: " + (item == null ? null : item.archiveKey()));
                if (exclude.contains(item.archiveKey()) || !done.add(item.archiveKey())) continue;
                try {
                    if (freezeOne(dossierId, item, assets)) saved++;
                    else skipped.add(item.archiveKey());
                } catch (RuntimeException e) {
                    failures.add(failure(item, e));
                }
            }
        }
        return new Pass(saved, skipped, failures);
    }

    /** false = chức năng chưa có mẫu V3 (không chốt được, trang tự lưu file). */
    private boolean freezeOne(String dossierId, Item item, Map<String, String> assets) {
        SourceContext context = item.context();
        Map<String, Object> values = withAssets(item.values() == null ? Map.of() : item.values(), assets);
        EesDocumentRenderer.Target target;
        if ("SUPPLEMENT".equals(item.kind())) {
            target = renderer.supplement(item.templateId(), context);
        } else {
            if (item.code() == null || item.code().isBlank()) throw new AppException(ErrorCode.INVALID_REQUEST, "Thiếu mã biểu mẫu.");
            target = renderer.form(item.code(), context);
            if (target != null) values = renderer.formValues(values, target.version());
        }
        if (target == null) return false;
        var resolved = renderer.resolve(target.version(), values, context);
        try {
            snapshots.save(DossierSnapshot.builder().dossierId(dossierId).archiveKey(item.archiveKey())
                    .templateId(target.templateId()).versionId(target.version().getId())
                    .valuesJson(JSON.writeValueAsString(storedSignatures(resolved.values())))
                    .contextJson(resolved.context() == null ? null : JSON.writeValueAsString(resolved.context()))
                    .fileName(fileName(item)).build());
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Dữ liệu không ghi được.");
        }
        return true;
    }

    /** Lý do kèm người xử lý — người nhận thông báo biết phải liên hệ ai. */
    static Failure failure(Item item, RuntimeException e) {
        String reason = e.getMessage() == null || e.getMessage().isBlank() ? "lỗi không xác định" : e.getMessage();
        String hint;
        if (e instanceof AppException a && a.getErrorCode() != null) {
            hint = switch (a.getErrorCode()) {
                case TEMPLATE_NOT_FOUND, TEMPLATE_VERSION_NOT_FOUND -> "Liên hệ Phòng TC-HC kiểm tra mẫu biểu của đợt (Cấu hình biểu mẫu).";
                case UNAUTHORIZED -> "Người này có thể không còn thuộc đơn vị — liên hệ Quản trị hệ thống kiểm tra đơn vị của tài khoản.";
                case USER_NOT_EXISTED, USER_NOT_FOUND -> "Liên hệ Quản trị hệ thống kiểm tra tài khoản.";
                default -> "Liên hệ Quản trị hệ thống.";
            };
        } else {
            hint = "Lỗi hệ thống — liên hệ quản trị kỹ thuật.";
        }
        log.warn("Không chốt được {}: {}", item.archiveKey(), reason);
        return new Failure(item.archiveKey(), documentName(item), reason + ". " + hint);
    }

    /** "Mẫu 01 — 01_gv1.cntt.test" cho thông báo. */
    static String documentName(Item item) {
        String key = item.archiveKey();
        String form = key.startsWith("MAU_0102:") ? "Mẫu 01" : key.startsWith("MAU_06:") ? "Mẫu 6" : key.startsWith("MAU_03:") ? "Mẫu 03"
                : key.equals("MAU_07") ? "Mẫu 07" : key.startsWith("BS:") ? "Mẫu bổ sung" : key;
        String file = item.fileName() == null ? "" : item.fileName().replaceAll("(?i)\\.(docx|xlsx)$", "");
        return file.isBlank() ? form : form + " — " + file;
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
