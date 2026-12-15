package fit.iuh.innovation.repository.form;

import fit.iuh.innovation.entity.DocumentSignature;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface DocumentSignatureRepository extends JpaRepository<DocumentSignature, String> {
    @Query("select s from DocumentSignature s where s.document.id in :documentIds")
    List<DocumentSignature> findByDocumentIds(@Param("documentIds") Collection<String> documentIds);

    List<DocumentSignature> findByInnovationIdOrderBySignedAtAsc(String innovationId);
}
