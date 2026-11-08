package fit.iuh.innovation.service.form.marker;

import fit.iuh.innovation.entity.TemplateVersion;
import fit.iuh.shared.exception.MarkerTemplateValidationException;

public final class TemplateEngines {
    /** v1: legacy positional fields; v2: {{marker}} text; v3: Word content controls (w:sdt tag "kltn:*"). */
    public static final String V1 = "v1", V2 = "v2", V3 = "v3";

    private TemplateEngines() {}
    public static String resolve(TemplateVersion version) {
        String engine = version == null ? null : version.getEngineVersion();
        if (engine == null || engine.isBlank() || engine.equals(V1)) return V1;
        if (engine.equals(V2)) return V2;
        if (engine.equals(V3)) return V3;
        throw new MarkerTemplateValidationException("Phiên bản engine không được hỗ trợ: " + engine);
    }
    /** Engines that store an original + compiled DOCX pair and a JSON field schema (v2 and v3). */
    public static boolean isCompiled(TemplateVersion version) {
        String engine = resolve(version);
        return engine.equals(V2) || engine.equals(V3);
    }
    public static void requireLegacy(TemplateVersion version) {
        // No-op: Allow backwards-compatible operations without blocking users on v2 templates
    }
}
