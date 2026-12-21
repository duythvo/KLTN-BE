package fit.iuh.innovation.service.form;

import fit.iuh.innovation.dto.request.form.DocumentGenerateRequest;

/** Service for handling document generation and form data storage. */
public interface DocumentGenerationService {

    /**
     * Stores form data and generates a filled .docx document.
     *
     * @param request The generation request containing the form data.
     * @return The ID of the generated GeneratedDocument entity.
     */
    String generateDocument(DocumentGenerateRequest request);

    /** Files of an innovation (its author, or faculty / council / administrators). */
    java.util.List<fit.iuh.innovation.dto.response.form.InnovationDocumentResponse>
            listForInnovation(String innovationId);

    /**
     * A generated document the current user may read (author, generator, or faculty / council /
     * administrators).
     */
    fit.iuh.innovation.entity.GeneratedDocument readable(String documentId);

    fit.iuh.innovation.service.form.marker.MarkerDocumentService.SavedInput readInput(
            String documentId);
}
