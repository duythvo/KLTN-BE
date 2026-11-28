package fit.iuh.evaluation.history;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface AchievementRecordRepository extends JpaRepository<AchievementRecord, String> {

    List<AchievementRecord> findByUserIdOrderByAcademicYearDescCreatedAtAsc(String userId);

    /** Cả khoa một lượt (chốt bộ hồ sơ). */
    List<AchievementRecord> findByUserIdInOrderByAcademicYearDescCreatedAtAsc(java.util.Collection<String> userIds);

    List<AchievementRecord> findBySubjectTypeAndDepartmentIdOrderByAcademicYearDescCreatedAtAsc(
            AchievementRecord.SubjectType subjectType, String departmentId);

    /** Dòng của cá nhân thuộc các user cho trước theo trạng thái (lãnh đạo đơn vị duyệt lịch sử cán bộ trong đơn vị). */
    List<AchievementRecord> findBySubjectTypeAndUserIdInAndStatusOrderByAcademicYearDesc(
            AchievementRecord.SubjectType subjectType, Collection<String> userIds, AchievementRecord.Status status);

    /** Kết quả chính thức của một quyết định khen thưởng (dòng hệ thống ghi khi ban hành). */
    List<AchievementRecord> findByAcademicYearAndSourceAndDecisionNumber(String academicYear, AchievementRecord.Source source, String decisionNumber);

    List<AchievementRecord> findBySubjectTypeAndStatusOrderByAcademicYearDesc(
            AchievementRecord.SubjectType subjectType, AchievementRecord.Status status);
}
