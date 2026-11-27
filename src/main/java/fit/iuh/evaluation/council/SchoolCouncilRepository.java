package fit.iuh.evaluation.council;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface SchoolCouncilRepository extends JpaRepository<SchoolCouncil, String> {
    Optional<SchoolCouncil> findByPeriodId(String periodId);

    /** Có tên trong ít nhất một Hội đồng trường (đang diễn ra hoặc đã qua — xem lại lịch sử). */
    @org.springframework.data.jpa.repository.Query("select count(c) > 0 from SchoolCouncil c join c.memberIds m where m = :userId")
    boolean existsMember(@org.springframework.data.repository.query.Param("userId") String userId);

    /** Các Hội đồng trường người này từng là thành viên, mới nhất trước. */
    @org.springframework.data.jpa.repository.Query("select c from SchoolCouncil c join c.memberIds m where m = :userId order by c.createdAt desc")
    java.util.List<SchoolCouncil> findByMember(@org.springframework.data.repository.query.Param("userId") String userId);
}
