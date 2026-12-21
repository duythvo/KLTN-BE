package fit.iuh.innovation.repository;

import fit.iuh.innovation.entity.SystemBackup;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Truy vấn các bản sao lưu hệ thống. */
public interface SystemBackupRepository extends JpaRepository<SystemBackup, String> {
    List<SystemBackup> findByStatus(SystemBackup.Status status);

    /** keyword không bao giờ null ("" khớp tất cả); tìm trong tên file, ghi chú và người tạo. */
    @Query(
            """
            select b from SystemBackup b
            where (:type is null or b.type = :type) and (:status is null or b.status = :status)
              and (lower(b.name) like lower(concat('%', :keyword, '%'))
                   or lower(coalesce(b.description, '')) like lower(concat('%', :keyword, '%'))
                   or lower(coalesce(b.createdBy, '')) like lower(concat('%', :keyword, '%')))
            """)
    Page<SystemBackup> search(
            @Param("type") SystemBackup.Type type,
            @Param("status") SystemBackup.Status status,
            @Param("keyword") String keyword,
            Pageable pageable);
}
