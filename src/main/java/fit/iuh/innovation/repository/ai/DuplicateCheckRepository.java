package fit.iuh.innovation.repository.ai;

import fit.iuh.innovation.entity.DuplicateCheck;
import fit.iuh.innovation.entity.enums.InnovationStatus;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Truy vấn kết quả AI kiểm tra trùng sáng kiến (bảng duplicate_check). */
public interface DuplicateCheckRepository extends JpaRepository<DuplicateCheck, String> {
    /** Sáng kiến (trừ nháp) cho đồng bộ kho của AI. */
    /**
     * Kho đối chiếu: không phải nháp, và (đã công nhận hoặc đợt chưa quá hạn giữ). expired không
     * được rỗng.
     */
    @Query(
            """
            select i.id from Innovation i left join i.innovationRound r
            where i.status <> :draft and (i.status = :recognized or r is null or r.id not in :expired) order by i.id""")
    Page<String> innovationIds(
            InnovationStatus draft,
            InnovationStatus recognized,
            java.util.Collection<String> expired,
            Pageable page);

    /**
     * Sáng kiến còn trong kho đối chiếu mà chưa có kết quả DONE (chưa kiểm tra, PENDING, FAILED,
     * LIMITED, TEXT_ONLY). expired không được rỗng. Bài lâu chưa thử nhất trước, kẻo bài lần nào
     * cũng lỗi chiếm hết lượt của đêm.
     */
    @Query(
            """
            select i.id from Innovation i left join i.innovationRound r left join DuplicateCheck c on c.innovationId = i.id
            where i.status not in :excluded and (i.status = :recognized or r is null or r.id not in :expired)
              and (c.innovationId is null or c.status <> fit.iuh.innovation.entity.DuplicateCheck.Status.DONE)
            order by c.checkDay nulls first, i.submittedAt, i.id""")
    List<String> idsToRetry(
            java.util.Collection<InnovationStatus> excluded,
            InnovationStatus recognized,
            java.util.Collection<String> expired,
            Pageable page);

    @Query("select c.innovationId from DuplicateCheck c where c.status = :status")
    List<String> idsByStatus(DuplicateCheck.Status status);

    /** Xếp các sáng kiến theo thứ tự nộp (nộp trước đứng trước). */
    @Query("select i.id from Innovation i where i.id in :ids order by i.submittedAt, i.id")
    List<String> idsInSubmitOrder(java.util.Collection<String> ids);
}
