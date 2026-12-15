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

    /** File đã tạo từ các mẫu một loại (vd. MAU_3 — biên bản họp đơn vị), mới nhất trước; lọc theo đợt nếu có. */
    @org.springframework.data.jpa.repository.Query("""
        select d from GeneratedDocument d join fetch d.formTemplate t left join fetch t.innovationRound r
        where t.templateType = :type and (:roundId is null or r.id = :roundId) order by d.createdAt desc
        """)
    List<GeneratedDocument> findByTemplateType(@org.springframework.data.repository.query.Param("type") String type,
                                               @org.springframework.data.repository.query.Param("roundId") String roundId);

    /** Văn bản một loại mẫu của các sáng kiến thuộc khoa (null: mọi khoa) ở các trạng thái cho trước — danh sách trưởng đơn vị ký. */
    @org.springframework.data.jpa.repository.Query("""
        select d from GeneratedDocument d join fetch d.formTemplate t join fetch d.templateVersion v join fetch d.innovation i
        left join fetch i.user u left join fetch u.department dep left join fetch i.innovationRound r
        where t.templateType = :type and i.status in :statuses
          and (:departmentId is null or dep.id = :departmentId) and (:roundId is null or r.id = :roundId)
        order by i.updatedAt desc
        """)
    List<GeneratedDocument> findForUnitSigning(@org.springframework.data.repository.query.Param("type") String type,
                                               @org.springframework.data.repository.query.Param("statuses") java.util.Collection<fit.iuh.innovation.entity.enums.InnovationStatus> statuses,
                                               @org.springframework.data.repository.query.Param("departmentId") String departmentId,
                                               @org.springframework.data.repository.query.Param("roundId") String roundId);

    /** Delete all generated documents for a template */
    void deleteByFormTemplateId(String formTemplateId);
}
