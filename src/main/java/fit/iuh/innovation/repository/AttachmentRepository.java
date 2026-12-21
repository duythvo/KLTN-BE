package fit.iuh.innovation.repository;

import fit.iuh.innovation.entity.Attachment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/** Truy vấn file đính kèm của sáng kiến. */
@Repository
public interface AttachmentRepository extends JpaRepository<Attachment, String> {}
