package fit.iuh.dto.response.form;

import fit.iuh.entity.enums.TemplateStatus;

public record MarkerTemplateUploadResponse(String id, String name, TemplateStatus status, TemplateVersionInfo version) {}
