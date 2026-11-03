package fit.iuh.innovation.service.form;

import fit.iuh.innovation.dto.request.form.TemplateFieldPositionUpdateRequest;
import fit.iuh.innovation.dto.request.form.TemplateFieldSaveRequest;
import fit.iuh.innovation.dto.response.form.DocumentGenerateResponse;
import fit.iuh.innovation.dto.response.form.TemplateFieldResponse;

import java.util.List;
import java.util.Map;

public interface TemplateFieldService {

    String renderPreviewHtml(String templateId);

    TemplateFieldResponse saveField(TemplateFieldSaveRequest request);

    List<TemplateFieldResponse> getFields(String templateId);

    void deleteField(String fieldId);

    TemplateFieldResponse updateField(String fieldId, TemplateFieldSaveRequest request);

    TemplateFieldResponse updateFieldPosition(String fieldId, TemplateFieldPositionUpdateRequest request);

    void clearAllFields(String templateId);

    void saveWordContent(String templateId, String htmlContent);

    DocumentGenerateResponse generateDocumentV2(String templateId, Map<String, Object> data);
}

