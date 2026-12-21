package fit.iuh.innovation.dto.response.form;

import fit.iuh.innovation.entity.TemplateVersion;
import fit.iuh.innovation.service.form.marker.TemplateEngines;
import tools.jackson.databind.JsonNode;

/** Thông tin một phiên bản biểu mẫu (số phiên bản, engine, mã băm file, schema). */
public record TemplateVersionInfo(
        String id,
        int versionNumber,
        String engineVersion,
        Integer schemaVersion,
        String originalFilePath,
        String compiledFilePath,
        String originalSha256,
        String compiledSha256,
        JsonNode fieldsV2Json,
        boolean archived) {
    public static TemplateVersionInfo from(TemplateVersion version) {
        if (version == null) return null;
        return new TemplateVersionInfo(
                version.getId(),
                version.getVersionNumber(),
                TemplateEngines.resolve(version),
                version.getSchemaVersion(),
                version.getOriginalFilePath(),
                version.getCompiledFilePath(),
                version.getOriginalSha256(),
                version.getCompiledSha256(),
                version.getFieldsV2Json() == null
                        ? null
                        : new tools.jackson.databind.ObjectMapper()
                                .readTree(version.getFieldsV2Json()),
                Boolean.TRUE.equals(version.getArchived()));
    }
}
