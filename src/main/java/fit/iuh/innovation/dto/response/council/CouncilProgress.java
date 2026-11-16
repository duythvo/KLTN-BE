package fit.iuh.innovation.dto.response.council;

import fit.iuh.innovation.entity.*;
import fit.iuh.innovation.entity.enums.CouncilStatus;
import fit.iuh.innovation.entity.enums.InnovationStatus;
import fit.iuh.innovation.service.council.CouncilScoringRules;
import java.util.*;
import java.util.stream.Collectors;

public record CouncilProgress(int passed, int rejected, int pending, int trackingOnly) {
    public static CouncilProgress calculate(Council council, List<CouncilInnovation> assignments, List<ReviewScore> scores) {
        Map<String, List<ReviewScore>> byInnovation = scores.stream()
                .filter(s -> s.getInnovation() != null)
                .collect(Collectors.groupingBy(s -> s.getInnovation().getId()));
        int passed = 0, rejected = 0, pending = 0, tracking = 0;
        for (CouncilInnovation assignment : assignments) {
            Innovation innovation = assignment.getInnovation();
            if (!innovation.isScore()) {
                tracking++;
                continue;
            }
            if (council.getReviewCouncilLevelEnum() == fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum.TRUONG) {
                if (innovation.getStatus() == InnovationStatus.TRUONG_APPROVED || innovation.getStatus() == InnovationStatus.FINAL_APPROVED) passed++;
                else if (innovation.getStatus() == InnovationStatus.TRUONG_REJECTED) rejected++;
                else pending++;
                continue;
            }
            if (council.getStatus() == CouncilStatus.COMPLETED) {
                if (innovation.getStatus() == InnovationStatus.KHOA_REJECTED
                        || innovation.getStatus() == InnovationStatus.TRUONG_REJECTED
                        && council.getReviewCouncilLevelEnum() == fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum.TRUONG) rejected++;
                else passed++;
                continue;
            }
            Set<String> eligible = CouncilScoringRules.eligibleMembers(council, innovation);
            List<ReviewScore> valid = CouncilScoringRules.eligibleScores(council, innovation,
                    byInnovation.getOrDefault(innovation.getId(), List.of()));
            Set<String> scored = valid.stream().map(s -> s.getCouncilMember().getId()).collect(Collectors.toSet());
            if (eligible.isEmpty() || !scored.containsAll(eligible)) pending++;
            else if (CouncilScoringRules.passes(council.getInnovationRound(),valid)) passed++;
            else rejected++;
        }
        return new CouncilProgress(passed, rejected, pending, tracking);
    }
}
