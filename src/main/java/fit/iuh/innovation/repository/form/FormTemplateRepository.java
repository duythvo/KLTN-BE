package fit.iuh.innovation.repository.form;

import fit.iuh.innovation.entity.FormTemplate;
import fit.iuh.innovation.entity.enums.TemplateStatus;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/** Truy vấn biểu mẫu. */
@Repository
public interface FormTemplateRepository extends JpaRepository<FormTemplate, String> {

    @org.springframework.data.jpa.repository.Lock(
            jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select t from FormTemplate t where t.id = :id")
    Optional<FormTemplate> findForMarkerUpdate(
            @org.springframework.data.repository.query.Param("id") String id);

    /** Mọi biểu mẫu của một đợt sáng kiến. */
    List<FormTemplate> findByInnovationRoundId(String roundId);

    /** Biểu mẫu theo đợt và trạng thái (vd. chỉ ACTIVE). */
    List<FormTemplate> findByInnovationRoundIdAndStatus(String roundId, TemplateStatus status);

    /** Một biểu mẫu cụ thể trong đợt. */
    Optional<FormTemplate> findByIdAndInnovationRoundId(String id, String roundId);

    /** Mọi biểu mẫu được đánh dấu thuộc Thư viện biểu mẫu. */
    List<FormTemplate> findByIsLibraryTemplateTrue();
}
