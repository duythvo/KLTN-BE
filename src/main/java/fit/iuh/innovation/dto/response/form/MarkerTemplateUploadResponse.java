package fit.iuh.innovation.dto.response.form;

import fit.iuh.innovation.entity.enums.TemplateStatus;

public record MarkerTemplateUploadResponse(
        String id, String name, TemplateStatus status, TemplateVersionInfo version) {}
