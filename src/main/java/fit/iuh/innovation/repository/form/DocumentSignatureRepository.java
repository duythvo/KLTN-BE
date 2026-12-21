package fit.iuh.innovation.repository.form;

import fit.iuh.innovation.entity.DocumentSignature;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Truy vấn chữ ký trên các văn bản đã tạo. */
public interface DocumentSignatureRepository extends JpaRepository<DocumentSignature, String> {
    @Query("select s from DocumentSignature s where s.document.id in :documentIds")
    List<DocumentSignature> findByDocumentIds(@Param("documentIds") Collection<String> documentIds);

    List<DocumentSignature> findByInnovationIdOrderBySignedAtAsc(String innovationId);
}
