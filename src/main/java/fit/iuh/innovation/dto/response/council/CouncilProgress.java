package fit.iuh.innovation.dto.response.council;

import fit.iuh.innovation.entity.*;
import fit.iuh.innovation.entity.enums.CouncilStatus;
import fit.iuh.innovation.entity.enums.InnovationStatus;
import fit.iuh.innovation.service.council.support.CouncilScoringRules;
import java.util.*;
import java.util.stream.Collectors;

/** Tiến độ của hội đồng: số sáng kiến đạt, không đạt, đang chờ và chỉ theo dõi. */
public record CouncilProgress(int passed, int rejected, int pending, int trackingOnly) {
    public static CouncilProgress calculate(
            Council council, List<CouncilInnovation> assignments, List<ReviewScore> scores) {
        Map<String, List<ReviewScore>> byInnovation =
                scores.stream()
                        .filter(s -> s.getInnovation() != null)
                        .collect(Collectors.groupingBy(s -> s.getInnovation().getId()));
        int passed = 0, rejected = 0, pending = 0, tracking = 0;
        for (CouncilInnovation assignment : assignments) {
            Innovation innovation = assignment.getInnovation();
            if (!innovation.isScore()) {
                tracking++;
                continue;
            }
            if (council.getReviewCouncilLevelEnum()
                    == fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum.TRUONG) {
                InnovationStatus status = innovation.getStatus();
                if (status == InnovationStatus.TRUONG_APPROVED
                        || status == InnovationStatus.FINAL_APPROVED) {
                    passed++;
                    continue;
                }
                if (status == InnovationStatus.TRUONG_REJECTED) {
                    rejected++;
                    continue;
                }
                if (status != InnovationStatus.PENDING_TRUONG_REVIEW) {
                    pending++;
                    continue;
                }
                // đang chờ chấm cấp Trường: như Khoa — đủ phiếu thì tạm tính đạt / không đạt
                // (hội đồng bỏ phiếu cũ không có phiếu chấm → chờ)
            } else if (council.getStatus() == CouncilStatus.COMPLETED) {
                if (innovation.getStatus() == InnovationStatus.KHOA_REJECTED
                        || innovation.getStatus() == InnovationStatus.TRUONG_REJECTED
                                && council.getReviewCouncilLevelEnum()
                                        == fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum
                                                .TRUONG) rejected++;
                else passed++;
                continue;
            }
            Set<String> eligible = CouncilScoringRules.eligibleMembers(council, innovation);
            List<ReviewScore> valid =
                    CouncilScoringRules.eligibleScores(
                            council,
                            innovation,
                            byInnovation.getOrDefault(innovation.getId(), List.of()));
            Set<String> scored =
                    valid.stream()
                            .map(s -> s.getCouncilMember().getId())
                            .collect(Collectors.toSet());
            if (eligible.isEmpty() || !scored.containsAll(eligible)) pending++;
            else if (CouncilScoringRules.passes(council.getInnovationRound(), valid)) passed++;
            else rejected++;
        }
        return new CouncilProgress(passed, rejected, pending, tracking);
    }
}
