package fit.iuh.evaluation.history;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PersonalHistoryRepository extends JpaRepository<PersonalHistoryRecord, String> {
    List<PersonalHistoryRecord> findByUserIdOrderByAcademicYearDescCreatedAtAsc(String userId);
}
