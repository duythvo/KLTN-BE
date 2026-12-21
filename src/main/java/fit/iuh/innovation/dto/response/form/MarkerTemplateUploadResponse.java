package fit.iuh.innovation.dto.response.form;

import fit.iuh.innovation.entity.enums.TemplateStatus;

/** Kết quả lưu biểu mẫu v3: id, tên, trạng thái và phiên bản vừa tạo. */
public record MarkerTemplateUploadResponse(
        String id, String name, TemplateStatus status, TemplateVersionInfo version) {}
