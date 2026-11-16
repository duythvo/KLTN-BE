package fit.iuh.innovation.repository.form;

import fit.iuh.innovation.entity.GeneratedDocument;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface GeneratedDocumentRepository extends JpaRepository<GeneratedDocument, String> {

    @Override
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"formTemplate", "templateVersion", "innovation"})
    Optional<GeneratedDocument> findById(String id);

    /** Find all generated documents for an innovation */
    List<GeneratedDocument> findByInnovationId(String innovationId);

    /** Find a specific generated document by ID and innovation */
    Optional<GeneratedDocument> findByIdAndInnovationId(String id, String innovationId);

    /** Find all generated documents for a template */
    List<GeneratedDocument> findByFormTemplateId(String formTemplateId);

    /** Delete all generated documents for a template */
    void deleteByFormTemplateId(String formTemplateId);
}
