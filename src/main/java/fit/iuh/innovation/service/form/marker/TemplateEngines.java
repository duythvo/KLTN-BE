package fit.iuh.innovation.service.form.marker;

import fit.iuh.innovation.entity.TemplateVersion;
import fit.iuh.shared.exception.MarkerTemplateValidationException;

/**
 * Engine biểu mẫu. Chỉ hỗ trợ v3 (content control trong Word, w:sdt tag "kltn:*"): các engine cũ
 * (v1 trường theo vị trí, v2 văn bản {{marker}}) đã gỡ. Biểu mẫu cũ có thể vẫn còn trong kho; chúng
 * được nhận diện và từ chối với thông báo rõ ràng.
 */
public final class TemplateEngines {
    public static final String V3 = "v3";

    private TemplateEngines() {}

    /** Engine ghi trên phiên bản ("v1" khi không ghi gì, như các biểu mẫu đầu tiên). */
    public static String resolve(TemplateVersion version) {
        String engine = version == null ? null : version.getEngineVersion();
        return engine == null || engine.isBlank() ? "v1" : engine;
    }

    /** Phiên bản thuộc engine v3. */
    public static boolean isV3(TemplateVersion version) {
        return V3.equals(resolve(version));
    }

    /** Từ chối biểu mẫu của engine đã gỡ (hoặc biểu mẫu không có phiên bản). */
    public static void requireV3(TemplateVersion version) {
        if (version == null)
            throw new MarkerTemplateValidationException("Biểu mẫu chưa có phiên bản Word v3.");
        if (!isV3(version))
            throw new MarkerTemplateValidationException(
                    "Biểu mẫu định dạng cũ ("
                            + resolve(version)
                            + ") không còn được hỗ trợ. Hãy tải lại file Word để tạo biểu mẫu v3.");
    }
}
