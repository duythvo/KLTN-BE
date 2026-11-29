package fit.iuh.evaluation.storage;

import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.service.storage.FileStorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Lưu trữ tệp của module Đánh giá trên MinIO qua {@link FileStorageService} dùng chung (PHASE-09 Giai đoạn 3).
 * <ul>
 *   <li>File mẫu nhập điểm tháng: {@value #MONTHLY_TEMPLATE_KEY} — tự đưa lên MinIO từ classpath ở lần tải đầu tiên.</li>
 *   <li>Bản scan chữ ký nộp hộ: {@code evaluations/{periodId}/proxy-signatures/{uuid}_{tên tệp}}.</li>
 * </ul>
 * CSDL chỉ lưu <b>object key</b>, không lưu URL; tải về luôn qua API có kiểm tra quyền.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class EvaluationFileStorage {

    // _v3: mẫu PHASE-16 (thêm 3 cột kỷ luật + sheet hướng dẫn; _v2: PHASE-11 chỉ A–D) — đổi key để MinIO nạp lại bản mới từ classpath
    public static final String MONTHLY_TEMPLATE_KEY = "templates/evaluation/danh_gia_thang_chuan_v3.xlsx";
    static final String MONTHLY_TEMPLATE_CLASSPATH = "template/evaluation/danh_gia_thang_chuan.xlsx";
    static final long MAX_SIGNATURE_BYTES = 10L * 1024 * 1024;

    /** Phần mở rộng cho phép → chữ ký đầu tệp (magic bytes) tương ứng. */
    private static final Map<String, byte[][]> SIGNATURE_TYPES = Map.of(
            "pdf", new byte[][]{{'%', 'P', 'D', 'F'}},
            "png", new byte[][]{{(byte) 0x89, 'P', 'N', 'G'}},
            "jpg", new byte[][]{{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF}},
            "jpeg", new byte[][]{{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF}});

    private final FileStorageService storage;

    // ---- File mẫu nhập điểm tháng ----

    /** Tải file mẫu từ MinIO; nếu chưa có thì đưa bản trong classpath lên rồi trả về; MinIO lỗi thì trả bản classpath. */
    public Resource monthlyRatingTemplate() {
        try {
            return storage.loadAsResource(MONTHLY_TEMPLATE_KEY);
        } catch (AppException notFoundOrDown) {
            ClassPathResource bundled = new ClassPathResource(MONTHLY_TEMPLATE_CLASSPATH);
            try (InputStream in = bundled.getInputStream()) {
                int slash = MONTHLY_TEMPLATE_KEY.lastIndexOf('/');
                storage.store(in, MONTHLY_TEMPLATE_KEY.substring(0, slash), MONTHLY_TEMPLATE_KEY.substring(slash + 1));
                log.info("Đã đưa file mẫu điểm tháng lên kho lưu trữ: {}", MONTHLY_TEMPLATE_KEY);
            } catch (Exception e) {
                log.warn("Không đưa được file mẫu điểm tháng lên kho lưu trữ, dùng bản trong classpath: {}", e.getMessage());
            }
            return bundled;
        }
    }

    // ---- Bản scan chữ ký nộp hộ ----

    /** Kiểm tra (PDF/JPG/PNG, tối đa 10 MB, đúng chữ ký đầu tệp) và lưu; trả về object key. */
    public String storeProxySignature(MultipartFile file, String periodId) {
        if (periodId == null || !periodId.matches("[A-Za-z0-9_-]{1,64}")) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Đợt đánh giá không hợp lệ.");
        }
        String safeName = validate(file);
        try {
            return storage.store(file, "evaluations/" + periodId + "/proxy-signatures", UUID.randomUUID() + "_" + safeName);
        } catch (AppException e) {
            throw e;
        } catch (Exception e) {
            throw new AppException(ErrorCode.MINIO_UPLOAD_FAILED);
        }
    }

    // ---- Bản scan hồ sơ thi đua đơn vị (Tờ trình, Biên bản họp, Báo cáo thành tích tập thể — PHASE-10 WP3) ----

    /** Kiểm tra (PDF/JPG/PNG, tối đa 10 MB, đúng chữ ký đầu tệp) và lưu theo đợt / đơn vị; trả về object key. */
    public String storeDossierScan(MultipartFile file, String periodId, String departmentId) {
        if (periodId == null || !periodId.matches("[A-Za-z0-9_-]{1,64}") || departmentId == null || !departmentId.matches("[A-Za-z0-9_-]{1,64}")) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Đợt đánh giá hoặc đơn vị không hợp lệ.");
        }
        String safeName = validate(file, DOSSIER_TYPES);
        try {
            return storage.store(file, "evaluations/" + periodId + "/dossier-scans/" + departmentId, UUID.randomUUID() + "_" + safeName);
        } catch (AppException e) {
            throw e;
        } catch (Exception e) {
            throw new AppException(ErrorCode.MINIO_UPLOAD_FAILED);
        }
    }

    /** File Word do hệ thống tạo cho bộ hồ sơ đã nộp (cùng thư mục / dạng khoá với bản scan hồ sơ của đơn vị). */
    public String storeDossierDocument(byte[] bytes, String periodId, String departmentId, String fileName) {
        if (periodId == null || !periodId.matches("[A-Za-z0-9_-]{1,64}") || departmentId == null || !departmentId.matches("[A-Za-z0-9_-]{1,64}")) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Đợt đánh giá hoặc đơn vị không hợp lệ.");
        }
        String base = fileName == null ? "" : fileName.replace('\\', '/');
        base = base.substring(base.lastIndexOf('/') + 1);
        int dot = base.lastIndexOf('.');
        String ext = dot >= 0 ? base.substring(dot + 1).toLowerCase(Locale.ROOT) : "docx";
        if (!ext.matches("docx|xlsx")) ext = "docx";
        String stem = (dot >= 0 ? base.substring(0, dot) : base).replaceAll("[^\\p{L}\\p{N}._-]+", "_");
        if (stem.isBlank()) stem = "ho_so";
        if (stem.length() > 80) stem = stem.substring(0, 80);
        try {
            return storage.store(new java.io.ByteArrayInputStream(bytes), "evaluations/" + periodId + "/dossier-scans/" + departmentId,
                    UUID.randomUUID() + "_" + stem + "." + ext);
        } catch (AppException e) {
            throw e;
        } catch (Exception e) {
            throw new AppException(ErrorCode.MINIO_UPLOAD_FAILED);
        }
    }

    /** Object key do hệ thống cấp cho bản scan hồ sơ của đúng đơn vị này. */
    public static boolean isDossierScanKey(String key, String departmentId) {
        return key != null && departmentId != null && !key.contains("..")
                && key.matches("evaluations/[A-Za-z0-9_-]{1,64}/dossier-scans/" + java.util.regex.Pattern.quote(departmentId) + "/[0-9a-f-]{36}_[^/\\\\]+");
    }

    /** Đơn vị trong object key bản scan hồ sơ (để kiểm tra quyền tải về); null nếu không phải key bản scan. */
    public static String dossierScanDepartment(String key) {
        var m = java.util.regex.Pattern.compile("evaluations/[A-Za-z0-9_-]{1,64}/dossier-scans/([A-Za-z0-9_-]{1,64})/[0-9a-f-]{36}_[^/\\\\]+").matcher(key == null ? "" : key);
        return m.matches() && !key.contains("..") ? m.group(1) : null;
    }

    /** Object key do chính hệ thống cấp cho bản scan chữ ký nộp hộ (chặn key trỏ sang tệp khác). */
    public static boolean isProxySignatureKey(String key) {
        return key != null && key.matches("evaluations/[A-Za-z0-9_-]{1,64}/proxy-signatures/[0-9a-f-]{36}_[^/\\\\]+")
                && !key.contains("..");
    }

    public Resource load(String objectKey) {
        return storage.loadAsResource(objectKey);
    }

    /** Tên tệp gốc (bỏ tiền tố uuid_) để đặt tên khi tải về. */
    public static String displayName(String objectKey) {
        String name = objectKey.substring(objectKey.lastIndexOf('/') + 1);
        return name.length() > 37 && name.charAt(36) == '_' ? name.substring(37) : name;
    }

    /** Hồ sơ đơn vị: bản scan hoặc file Word / Excel do hệ thống điền (PHASE-14). */
    private static final Map<String, byte[][]> DOSSIER_TYPES = Map.of(
            "pdf", new byte[][]{{'%', 'P', 'D', 'F'}},
            "png", new byte[][]{{(byte) 0x89, 'P', 'N', 'G'}},
            "jpg", new byte[][]{{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF}},
            "jpeg", new byte[][]{{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF}},
            "docx", new byte[][]{{'P', 'K', 3, 4}},
            "xlsx", new byte[][]{{'P', 'K', 3, 4}});

    static String validate(MultipartFile file) {
        return validate(file, SIGNATURE_TYPES);
    }

    static String validate(MultipartFile file, Map<String, byte[][]> types) {
        if (file == null || file.isEmpty()) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Chưa chọn tệp bản scan chữ ký.");
        }
        if (file.getSize() > MAX_SIGNATURE_BYTES) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Tệp vượt quá 10 MB.");
        }
        String original = file.getOriginalFilename() != null ? file.getOriginalFilename() : "";
        String base = original.replace('\\', '/');
        base = base.substring(base.lastIndexOf('/') + 1);
        int dot = base.lastIndexOf('.');
        String ext = dot >= 0 ? base.substring(dot + 1).toLowerCase(Locale.ROOT) : "";
        byte[][] magics = types.get(ext);
        if (magics == null) {
            throw new AppException(ErrorCode.INVALID_REQUEST, types == SIGNATURE_TYPES ? "Chỉ chấp nhận tệp PDF, JPG hoặc PNG." : "Chỉ chấp nhận tệp PDF, JPG, PNG, DOCX hoặc XLSX.");
        }
        byte[] head;
        try (InputStream in = file.getInputStream()) {
            head = in.readNBytes(8);
        } catch (IOException e) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Không đọc được tệp tải lên.");
        }
        boolean matches = Arrays.stream(magics).anyMatch(m -> head.length >= m.length
                && Arrays.equals(Arrays.copyOf(head, m.length), m));
        if (!matches) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Nội dung tệp không đúng định dạng ." + ext + ".");
        }
        String stem = base.substring(0, dot).replaceAll("[^\\p{L}\\p{N}._-]+", "_");
        if (stem.isBlank()) stem = "scan";
        if (stem.length() > 80) stem = stem.substring(0, 80);
        return stem + "." + ext;
    }
}
