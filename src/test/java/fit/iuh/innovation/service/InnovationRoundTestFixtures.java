package fit.iuh.innovation.service;

import fit.iuh.innovation.entity.InnovationPhase;
import fit.iuh.innovation.entity.InnovationRound;
import fit.iuh.innovation.entity.enums.InnovationRoundStatus;
import fit.iuh.innovation.entity.enums.PhaseTypeEnum;
import fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum;
import fit.iuh.innovation.service.innovation.support.InnovationSchedule;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Date;
import java.util.Set;

final class InnovationRoundTestFixtures {
    private InnovationRoundTestFixtures() {}

    static Date date(LocalDate date) {
        return Date.from(date.atStartOfDay(ZoneOffset.UTC).toInstant());
    }

    static InnovationPhase phase(
            PhaseTypeEnum type,
            int order,
            LocalDate start,
            LocalDate end,
            ReviewCouncilLevelEnum level) {
        return InnovationPhase.builder()
                .name(type.name())
                .phaseType(type)
                .phaseOrder(order)
                .startDate(date(start))
                .endDate(date(end))
                .reviewCouncilLevel(level)
                .build();
    }

    static InnovationRound accepting() {
        return round(0, ReviewCouncilLevelEnum.KHOA);
    }

    static InnovationRound scoring(ReviewCouncilLevelEnum level) {
        return round(-5, level);
    }

    static fit.iuh.innovation.entity.InnovationDecision scoringDecision() {
        return fit.iuh.innovation.entity.InnovationDecision.builder()
                .scoringCriteria(
                        Set.of(
                                fit.iuh.innovation.entity.ScoringCriteria.builder()
                                        .id("criterion")
                                        .name("Criteria")
                                        .maxScore(100)
                                        .build()))
                .build();
    }

    static tools.jackson.databind.JsonNode scoreContent(int score) {
        return new tools.jackson.databind.ObjectMapper()
                .readTree(
                        "{\"criteriaScores\":[{\"id\":\"criterion\",\"score\":"
                                + score
                                + "}],\"comment\":\"Review\",\"strengths\":\"Giải pháp mới\",\"weaknesses\":\"Phạm vi hẹp\",\"recommendations\":\"Mở rộng áp dụng\"}");
    }

    private static InnovationRound round(int shift, ReviewCouncilLevelEnum level) {
        LocalDate start = InnovationSchedule.today().plusDays(shift - 2);
        return InnovationRound.builder()
                .innovationDecision(scoringDecision())
                .id("round-1")
                .name("Test round")
                .innovationRoundStatus(InnovationRoundStatus.ACTIVE)
                .startDate(date(start))
                .endDate(date(start.plusDays(14)))
                .innovationPhases(
                        Set.of(
                                phase(PhaseTypeEnum.SUBMISSION, 1, start, start.plusDays(4), null),
                                phase(
                                        PhaseTypeEnum.SCORING,
                                        2,
                                        start.plusDays(5),
                                        start.plusDays(9),
                                        level),
                                phase(
                                        PhaseTypeEnum.ANNOUNCEMENT,
                                        3,
                                        start.plusDays(10),
                                        start.plusDays(14),
                                        null)))
                .build();
    }
}
