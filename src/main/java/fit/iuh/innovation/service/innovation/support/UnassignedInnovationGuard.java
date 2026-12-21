package fit.iuh.innovation.service.innovation.support;

import fit.iuh.innovation.entity.Innovation;
import fit.iuh.innovation.entity.enums.InnovationStatus;
import fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum;
import fit.iuh.innovation.repository.council.CouncilInnovationRepository;
import fit.iuh.innovation.repository.innovation.InnovationRepository;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Không đóng Chấm cấp Khoa khi còn sáng kiến có chấm điểm đã nộp mà chưa xếp vào hội đồng khoa nào
 * (2026-12-15): đóng lúc đó thì bài kẹt ở "Đã nộp" — không ai chấm, không có kết luận, không lên
 * được cấp Trường.
 */
@Component
@RequiredArgsConstructor
public class UnassignedInnovationGuard {
    private final InnovationRepository innovations;
    private final CouncilInnovationRepository assignments;

    /** departmentId = null: mọi khoa của đợt. */
    public List<Innovation> unassigned(String roundId, String departmentId) {
        return innovations.findAllById(innovations.findIdsByRoundId(roundId)).stream()
                .filter(Innovation::isScore)
                .filter(
                        i ->
                                i.getStatus() == InnovationStatus.SUBMITTED
                                        || i.getStatus() == InnovationStatus.PENDING_KHOA_REVIEW)
                .filter(
                        i ->
                                departmentId == null
                                        || (i.getUser() != null
                                                && i.getUser().getDepartment() != null
                                                && Objects.equals(
                                                        departmentId,
                                                        i.getUser().getDepartment().getId())))
                .filter(
                        i ->
                                !assignments.existsElsewhere(
                                        i.getId(), ReviewCouncilLevelEnum.KHOA, roundId, ""))
                .toList();
    }

    /**
     * Chặn khi khoa còn sáng kiến có chấm điểm đã nộp mà chưa vào hội đồng khoa (null = mọi khoa).
     */
    public void requireNone(String roundId, String departmentId) {
        var left = unassigned(roundId, departmentId);
        if (left.isEmpty()) return;
        String names =
                left.stream()
                        .limit(3)
                        .map(i -> "“" + i.getInnovationName() + "”")
                        .reduce((a, b) -> a + ", " + b)
                        .orElse("");
        throw new AppException(
                ErrorCode.INVALID_REQUEST,
                "Còn "
                        + left.size()
                        + " sáng kiến đã nộp chưa xếp vào hội đồng khoa ("
                        + names
                        + (left.size() > 3 ? "…" : "")
                        + "). Hãy xếp vào hội đồng (hoặc lập hội đồng) trước khi kết thúc Chấm cấp Khoa.");
    }
}
