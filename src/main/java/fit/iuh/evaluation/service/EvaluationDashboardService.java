package fit.iuh.evaluation.service;

import fit.iuh.evaluation.entity.PersonalEvaluation;
import fit.iuh.evaluation.entity.enums.PersonalEvaluationStatus;
import fit.iuh.evaluation.policy.EvaluationAccessPolicy;
import fit.iuh.evaluation.repository.EmulationDossierRepository;
import fit.iuh.evaluation.repository.PersonalEvaluationRepository;
import fit.iuh.evaluation.repository.UnitEvaluationRepository;
import fit.iuh.shared.entity.Department;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.repository.department.DepartmentRepository;
import fit.iuh.shared.repository.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Trang Tổng quan đánh giá & thi đua: số liệu một đợt. Toàn trường / Hội đồng trường xem mọi đơn vị (lọc được theo đơn vị);
 * lãnh đạo / thư ký / QTV khoa chỉ đơn vị mình; người khác không có số liệu tổng hợp.
 */
public interface EvaluationDashboardService {
    /** Một đơn vị: số cán bộ phải kê khai, đã nộp, đơn vị đã duyệt, đã bình xét; trạng thái Mẫu 07 và hồ sơ thi đua. */
    public record UnitRow(String id, String name, int staff, int submitted, int approved, int reviewed,
                          String unitEvaluationStatus, String dossierStatus) {}

    /**
     * staff: cán bộ phải kê khai (isEvaluatedStaff); notStarted: chưa tạo hồ sơ. byStatus: trạng thái hồ sơ cá nhân.
     * ratings: xếp loại mới nhất (trường > đơn vị > tự xếp) của hồ sơ đã nộp. titles: danh hiệu đăng ký trên hồ sơ đã nộp.
     */
    public record Statistics(int staff, int notStarted, Map<String, Long> byStatus, Map<String, Long> ratings,
                             Map<String, Long> titles, List<UnitRow> units, List<Person> followUps, Quota quota,
                             List<SubmittedRow> submittedList, UnitResult unitResult) {
        Statistics withQuota(Quota q) {
            return new Statistics(staff, notStarted, byStatus, ratings, titles, units, followUps, q, submittedList, unitResult);
        }
    }

    /** Chỉ trang đơn vị: từng hồ sơ đã nộp — tự xếp loại, danh hiệu đăng ký, đơn vị xếp loại, trường xếp loại, trạng thái. */
    public record SubmittedRow(String fullName, String personalId, String selfRating, List<String> titles,
                               String unitRating, String schoolRating, String status,
                               /** danh hiệu đơn vị đề nghị sau bình xét (khoa đã nộp); null = chưa nộp */
                               List<String> unitTitles) {}

    /** Chỉ trang đơn vị: đơn vị tự đánh giá (Mẫu 07) + danh hiệu tập thể đề nghị, so với kết quả Nhà trường duyệt. */
    public record UnitResult(String proposedRating, String titleProposed, String schoolRating, String schoolTitle,
                             String unitEvaluationStatus, String dossierStatus) {}

    /** Người cần đôn đốc (chỉ trang đơn vị): NOT_STARTED chưa tạo hồ sơ, DRAFT, RETURNED, WAITING chờ đơn vị duyệt. */
    public record Person(String userId, String fullName, String personalId, String category, String evaluationId, String note) {}

    /** Trần CSTĐCS toàn trường (chỉ trang toàn trường): ldtt LĐTT được công nhận, ceiling = 20%, groupA khoa đề nghị; ready = hết hồ sơ chờ thẩm định. */
    public record Quota(boolean ready, int ldtt, int ceiling, int groupA) {}

    /** Số liệu trong một transaction (isEvaluatedStaff đọc roles); trần CSTĐCS tính riêng để lỗi ở đó không làm hỏng số liệu. */
    Statistics statistics(String periodId, String departmentId);
}
