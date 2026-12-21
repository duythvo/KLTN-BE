package fit.iuh.innovation.service.form.marker;

import fit.iuh.innovation.entity.TemplateVersion;
import fit.iuh.shared.exception.MarkerTemplateValidationException;

/**
 * Template engines. Only v3 (Word content controls, w:sdt tag "kltn:*") is supported: the older
 * engines (v1 positional fields, v2 {{marker}} text) were removed. Their templates may still be
 * stored; they are reported as such and refused with a clear message.
 */
public final class TemplateEngines {
    public static final String V3 = "v3";

    private TemplateEngines() {}

    /**
     * The engine stored on the version ("v1" when none was recorded, as for the first templates).
     */
    public static String resolve(TemplateVersion version) {
        String engine = version == null ? null : version.getEngineVersion();
        return engine == null || engine.isBlank() ? "v1" : engine;
    }

    public static boolean isV3(TemplateVersion version) {
        return V3.equals(resolve(version));
    }

    /** Refuses a template of a removed engine (or a template without a version). */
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
