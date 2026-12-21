package fit.iuh.innovation.service.innovation;

import fit.iuh.innovation.dto.request.innovation.*;
import fit.iuh.innovation.dto.response.ScoringCriteriaResponse;
import fit.iuh.innovation.entity.*;
import fit.iuh.shared.exception.*;
import java.util.*;

/**
 * Thư viện bộ quy tắc chấm (quyết định ban hành): tiêu chí, điểm đạt, ngưỡng lệch, file quyết định.
 *
 * <p>Mỗi đợt dùng một <b>bản sao</b> của bộ trong thư viện ({@link #forRound}), nên sửa thư viện
 * không ảnh hưởng đợt cũ. Bộ đã được dùng hoặc đã ngừng thì không sửa được, chỉ tạo bộ mới từ nó.
 */
public interface ScoringRuleSetService {
    /** Một bộ quy tắc để hiển thị. {@code used}: đã có đợt dùng hoặc đã được sao chép. */
    public record RuleSet(
            String id,
            String decisionNumber,
            String title,
            Date issuedDate,
            String contentGuide,
            int passingScore,
            boolean defaultRule,
            boolean archived,
            boolean used,
            List<ScoringCriteriaResponse> scoringCriteria,
            String decisionFileName,
            int deviationThreshold,
            int criterionDeviationPct) {}

    /** Toàn bộ thư viện (mới nhất trước), có hoặc không gồm bộ đã ngừng dùng. */
    List<RuleSet> list(boolean includeArchived);

    /**
     * Thư viện quyết định có lọc (status: ALL / ACTIVE / DEFAULT / ARCHIVED; từ khoá không dấu trên
     * tên + số QĐ) và phân trang.
     */
    fit.iuh.shared.dto.response.PageResponse<RuleSet> search(
            String keyword, String status, int page, int size);

    /** Một bộ trong thư viện. */
    RuleSet get(String id);

    /** Bộ mặc định (dùng khi đợt không chọn bộ nào). */
    RuleSet defaults();

    /** Thêm bộ mới vào thư viện. */
    RuleSet create(InnovationDecisionRequest request);

    /** Sửa bộ chưa được dùng và chưa ngừng. */
    RuleSet update(String id, InnovationDecisionRequest request);

    /** Đặt làm bộ mặc định (bỏ cờ mặc định của bộ khác). */
    RuleSet makeDefault(String id);

    /** Ngừng dùng một bộ (không được là bộ mặc định). */
    RuleSet archive(String id);

    /** Tạo quyết định riêng cho đợt từ cấu hình gửi lên (không gửi thì chép bộ mặc định). */
    InnovationDecision forRound(InnovationDecisionRequest request);

    /**
     * Áp cấu hình vào quyết định: chép thông tin / file từ bộ nguồn nếu có, ghi đè các trường được
     * gửi và kiểm tra bộ tiêu chí.
     */
    void configure(InnovationDecision target, InnovationDecisionRequest request);
}
