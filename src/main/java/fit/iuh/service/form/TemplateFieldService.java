package fit.iuh.service.form;

import fit.iuh.dto.request.form.TemplateFieldSaveRequest;
import fit.iuh.dto.response.form.DocumentGenerateResponse;
import fit.iuh.dto.response.form.TemplateFieldResponse;

import java.util.List;
import java.util.Map;

public interface TemplateFieldService {

    String renderPreviewHtml(String templateId);

    TemplateFieldResponse saveField(TemplateFieldSaveRequest request);

    List<TemplateFieldResponse> getFields(String templateId);

    void deleteField(String fieldId);

    DocumentGenerateResponse generateDocumentV2(String templateId, Map<String, Object> data);

    void applyFieldsToDoc(org.apache.poi.xwpf.usermodel.XWPFDocument doc, List<fit.iuh.entity.TemplateField> allFields, Map<String, Object> data);
}

