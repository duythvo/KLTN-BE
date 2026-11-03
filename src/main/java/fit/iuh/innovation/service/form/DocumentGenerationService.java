package fit.iuh.innovation.service.form;

import fit.iuh.innovation.dto.request.form.DocumentGenerateRequest;

/**
 * Service for handling document generation and form data storage.
 */
public interface DocumentGenerationService {

    /**
     * Stores form data and generates a filled .docx document.
     *
     * @param request The generation request containing the form data.
     * @return The ID of the generated GeneratedDocument entity.
     */
    String generateDocument(DocumentGenerateRequest request);
}
