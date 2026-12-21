package fit.iuh.innovation.repository.innovation;

import fit.iuh.innovation.entity.DepartmentRoundSchedule;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Truy vấn lịch riêng của khoa trong đợt. */
public interface DepartmentRoundScheduleRepository
        extends JpaRepository<DepartmentRoundSchedule, String> {
    @Query(
            "select s from DepartmentRoundSchedule s join fetch s.department where s.innovationRound.id = :roundId and s.department.id = :departmentId")
    Optional<DepartmentRoundSchedule> findOne(
            @Param("roundId") String roundId, @Param("departmentId") String departmentId);

    @Query(
            "select s from DepartmentRoundSchedule s join fetch s.department where s.innovationRound.id = :roundId order by s.department.departmentName")
    List<DepartmentRoundSchedule> findByRound(@Param("roundId") String roundId);
}
