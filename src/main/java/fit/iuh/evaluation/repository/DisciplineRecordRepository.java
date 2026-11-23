package fit.iuh.evaluation.repository;

import fit.iuh.evaluation.entity.DisciplineRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

@Repository
public interface DisciplineRecordRepository extends JpaRepository<DisciplineRecord, String> {
    List<DisciplineRecord> findByUserId(String userId);

    /** Kỷ luật của đợt (nạp cùng file điểm tháng, cột kỷ luật). */
    List<DisciplineRecord> findByPeriodIdAndUserIdIn(String periodId, java.util.Collection<String> userIds);

    /** Xoá kỷ luật đã nạp cùng điểm tháng của những người này trong đợt (trước khi ghi bản mới). */
    @org.springframework.data.jpa.repository.Modifying
    void deleteByPeriodIdAndSourceAndUserIdIn(String periodId, String source, java.util.Collection<String> userIds);

    @Query("SELECT d FROM DisciplineRecord d WHERE d.userId = :userId AND " +
           "(d.effectiveFrom <= :endDate AND (d.effectiveTo IS NULL OR d.effectiveTo >= :startDate))")
    List<DisciplineRecord> findActiveDisciplinesInPeriod(
            @Param("userId") String userId,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate
    );

    @Query("SELECT d FROM DisciplineRecord d WHERE d.userId IN :userIds AND " +
           "(d.effectiveFrom <= :endDate AND (d.effectiveTo IS NULL OR d.effectiveTo >= :startDate))")
    List<DisciplineRecord> findActiveDisciplinesForUsersInPeriod(
            @Param("userIds") List<String> userIds,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate
    );
}

