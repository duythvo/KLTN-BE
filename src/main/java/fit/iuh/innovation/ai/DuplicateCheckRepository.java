package fit.iuh.innovation.ai;

import fit.iuh.innovation.entity.enums.InnovationStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface DuplicateCheckRepository extends JpaRepository<DuplicateCheck, String> {
    /** Sáng kiến (trừ nháp) cho đồng bộ kho của AI. */
    @Query("select i.id from Innovation i where i.status <> :draft order by i.id")
    Page<String> innovationIds(InnovationStatus draft, Pageable page);

    /** Sáng kiến ở trạng thái status chưa có kết quả hoặc lần trước lỗi. */
    @Query("""
            select i.id from Innovation i where i.status = :status and not exists
              (select 1 from DuplicateCheck c where c.innovationId = i.id and c.status <> fit.iuh.innovation.ai.DuplicateCheck.Status.FAILED)
            order by i.submittedAt""")
    List<String> idsToRetry(InnovationStatus status, Pageable page);
}
