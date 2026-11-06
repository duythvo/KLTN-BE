package fit.iuh.innovation.service.form.marker;

import fit.iuh.innovation.entity.TemplateVersion;
import fit.iuh.shared.exception.MarkerTemplateValidationException;

public final class TemplateEngines {
    private TemplateEngines() {}
    public static String resolve(TemplateVersion version) {
        String engine = version == null ? null : version.getEngineVersion();
        if (engine == null || engine.isBlank() || engine.equals("v1")) return "v1";
        if (engine.equals("v2")) return "v2";
        throw new MarkerTemplateValidationException("Phiên bản engine không được hỗ trợ: " + engine);
    }
    public static void requireLegacy(TemplateVersion version) {
        if (!resolve(version).equals("v1")) throw new MarkerTemplateValidationException(
                "Template này dùng marker v2. Thao tác của editor/generator v1 không được phép thay đổi hoặc xuất file này.");
    }
}
