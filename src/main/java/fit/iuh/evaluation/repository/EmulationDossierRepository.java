package fit.iuh.evaluation.repository;

import fit.iuh.evaluation.entity.EmulationDossier;
import fit.iuh.evaluation.entity.enums.EmulationDossierStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface EmulationDossierRepository extends JpaRepository<EmulationDossier, String> {

    Optional<EmulationDossier> findByPeriodIdAndDepartmentId(String periodId, String departmentId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT d FROM EmulationDossier d WHERE d.period.id = :periodId AND d.departmentId = :departmentId")
    Optional<EmulationDossier> findByPeriodIdAndDepartmentIdWithLock(
            @Param("periodId") String periodId,
            @Param("departmentId") String departmentId
    );

    List<EmulationDossier> findByPeriodId(String periodId);

    /** Bình xét online: [periodId, departmentId, lịch] của các đơn vị đã đặt lịch ở đợt đang mở — chỉ 3 cột (tác vụ định kỳ). */
    @Query("SELECT d.period.id, d.departmentId, d.voteScheduleJson FROM EmulationDossier d WHERE d.voteScheduleJson IS NOT NULL AND d.period.status = :status")
    List<Object[]> findVoteSchedules(@Param("status") fit.iuh.evaluation.entity.enums.PeriodStatus status);

    /** [periodId, lịch] của một đơn vị ở các đợt đang mở (trang bỏ phiếu mở vòng tới giờ). */
    @Query("SELECT d.period.id, d.voteScheduleJson FROM EmulationDossier d WHERE d.departmentId = :departmentId AND d.voteScheduleJson IS NOT NULL AND d.period.status = :status")
    List<Object[]> findVoteSchedulesOfDepartment(@Param("departmentId") String departmentId, @Param("status") fit.iuh.evaluation.entity.enums.PeriodStatus status);
    List<EmulationDossier> findByDepartmentId(String departmentId);

    List<EmulationDossier> findByPeriodIdAndStatus(String periodId, EmulationDossierStatus status);
}

