package fit.iuh.innovation.repository.form;

import fit.iuh.innovation.entity.TemplateVersion;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/** Truy vấn phiên bản biểu mẫu. */
@Repository
public interface TemplateVersionRepository extends JpaRepository<TemplateVersion, String> {

    /** Mọi phiên bản của biểu mẫu, mới nhất trước. */
    List<TemplateVersion> findByFormTemplateIdOrderByVersionNumberDesc(String templateId);

    /** Phiên bản mới nhất (số phiên bản lớn nhất) của biểu mẫu. */
    Optional<TemplateVersion> findTopByFormTemplateIdOrderByVersionNumberDesc(String templateId);

    /** Biểu mẫu đã có phiên bản nào chưa. */
    boolean existsByFormTemplateId(String templateId);

    /** Số phiên bản của biểu mẫu (dùng tính số phiên bản kế tiếp). */
    int countByFormTemplateId(String templateId);
}
