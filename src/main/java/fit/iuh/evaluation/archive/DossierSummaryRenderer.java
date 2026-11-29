package fit.iuh.evaluation.archive;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import fit.iuh.evaluation.export.Mau03Workbook;
import fit.iuh.evaluation.storage.EvaluationFileStorage;
import fit.iuh.evaluation.template.EesDocumentRenderer;
import fit.iuh.innovation.dto.request.form.SourceContext;
import fit.iuh.innovation.service.form.marker.MarkerDocumentService;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Lúc nộp hồ sơ đơn vị (2026-11-29): server tự điền và lưu 3 file tổng hợp (Tờ trình, Bảng tổng hợp Mẫu 3, Báo cáo tập thể)
 * từ dữ liệu trang gửi kèm request nộp — trình duyệt không còn tải file về rồi tải lên lại.
 */
@Component
@RequiredArgsConstructor
public class DossierSummaryRenderer {
    /** Trang nhận mã này thì quay về cách cũ (trình duyệt điền mẫu {tenBien} rồi tải lên). */
    public static final String NO_TEMPLATE = "SUMMARY_TEMPLATE_MISSING";
    private static final ObjectMapper JSON = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
    /** 3 file song song: mỗi file chờ điền mẫu và lưu MinIO; nhiều hơn không lợi trên máy chủ 2 nhân. */
    private static final ExecutorService POOL = Executors.newFixedThreadPool(3, r -> {
        Thread t = new Thread(r, "dossier-summary");
        t.setDaemon(true);
        return t;
    });

    private final EesDocumentRenderer renderer;
    private final MarkerDocumentService markerDocuments;
    private final EvaluationFileStorage files;

    /** slot: PROPOSAL (Tờ trình) | SUMMARY (Mẫu 3, values = dữ liệu bảng) | COLLECTIVE (Mẫu 4/5). */
    public record Doc(String slot, String code, Map<String, Object> values, SourceContext context, String fileName) {}

    /** Điền và lưu từng file; trả về slot → object key. Thiếu mẫu V3 của Tờ trình / Mẫu 4-5 → lỗi {@link #NO_TEMPLATE}. */
    public Map<String, String> renderAndStore(String periodId, String departmentId, List<Doc> docs) {
        if (docs == null || docs.isEmpty()) return Map.of();
        for (Doc d : docs)
            if (!"SUMMARY".equals(d.slot()) && renderer.form(d.code(), d.context()) == null)
                throw new AppException(ErrorCode.INVALID_REQUEST, NO_TEMPLATE);
        var security = SecurityContextHolder.getContext(); // ngữ cảnh hệ thống của mẫu đọc theo người đang nộp
        List<CompletableFuture<Map.Entry<String, String>>> jobs = docs.stream().map(d -> CompletableFuture.supplyAsync(() -> {
            SecurityContextHolder.setContext(security);
            try {
                return Map.entry(d.slot(), files.storeDossierDocument(bytes(d), periodId, departmentId, d.fileName()));
            } finally {
                SecurityContextHolder.clearContext();
            }
        }, POOL)).toList();
        Map<String, String> out = new HashMap<>();
        try {
            for (var j : jobs) { var e = j.join(); out.put(e.getKey(), e.getValue()); }
        } catch (CompletionException e) {
            if (e.getCause() instanceof RuntimeException re) throw re;
            throw e;
        }
        return out;
    }

    private byte[] bytes(Doc d) {
        Map<String, Object> values = d.values() == null ? Map.of() : d.values();
        if ("SUMMARY".equals(d.slot())) {
            try {
                return Mau03Workbook.fill(JSON.convertValue(values, Mau03Workbook.Data.class));
            } catch (java.io.IOException e) {
                throw new AppException(ErrorCode.INVALID_REQUEST, "Không tạo được Bảng tổng hợp (Mẫu 3): " + e.getMessage());
            }
        }
        var target = renderer.form(d.code(), d.context());
        return markerDocuments.preview(target.templateId(), target.version().getId(), renderer.formValues(values, target.version()), d.context());
    }
}
