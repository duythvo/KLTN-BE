package fit.iuh.innovation.repository;

import fit.iuh.innovation.entity.AdminAuditEvent;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Truy vấn nhật ký thao tác quản trị. */
public interface AdminAuditRepository extends JpaRepository<AdminAuditEvent, String> {
    /** Lịch sử chấm lại / chấp nhận lệch theo phiếu (target = scoreId), cũ → mới. */
    java.util.List<AdminAuditEvent> findByTargetInAndActionInOrderByCreatedAtAsc(
            java.util.Collection<String> targets, java.util.Collection<String> actions);

    /** keyword và action không bao giờ null ("" khớp tất cả). */
    @Query(
            """
            select e from AdminAuditEvent e
            where (:action = '' or e.action = :action)
              and (lower(coalesce(e.actor, '')) like lower(concat('%', :keyword, '%'))
                   or lower(coalesce(e.target, '')) like lower(concat('%', :keyword, '%')))
            """)
    Page<AdminAuditEvent> search(
            @Param("action") String action, @Param("keyword") String keyword, Pageable pageable);
}
