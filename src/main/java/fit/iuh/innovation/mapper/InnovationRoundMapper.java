package fit.iuh.innovation.mapper;

import fit.iuh.innovation.dto.request.innovation.InnovationRoundCreationRequest;
import fit.iuh.innovation.dto.response.InnovationPhaseResponse;
import fit.iuh.innovation.dto.response.InnovationRoundCreationResponse;
import fit.iuh.innovation.dto.response.InnovationRoundResponse;
import fit.iuh.innovation.entity.InnovationPhase;
import fit.iuh.innovation.entity.InnovationRound;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/** MapStruct: chuyển đợt sáng kiến giữa entity và DTO. */
@Mapper(
        componentModel = "spring",
        uses = {InnovationDecisionMapper.class})
public interface InnovationRoundMapper {

    @Mapping(target = "academicYear", source = "acedamicYear")
    @Mapping(target = "description", source = "description")
    @Mapping(
            target = "phaseCount",
            expression =
                    "java(innovationRound.getInnovationPhases() != null ? innovationRound.getInnovationPhases().size() : 0)")
    @Mapping(
            target = "criteriaCount",
            expression =
                    "java(innovationRound.getInnovationDecision() != null && innovationRound.getInnovationDecision().getScoringCriteria() != null ? innovationRound.getInnovationDecision().getScoringCriteria().size() : 0)")
    InnovationRoundResponse toInnovationRoundResponse(InnovationRound innovationRound);

    @Mapping(
            target = "innovationRound",
            expression = "java(toInnovationRoundResponse(innovationRound))")
    @Mapping(target = "innovationDecisionResponse", source = "innovationDecision")
    @Mapping(
            target = "innovationPhases",
            expression = "java(toSortedPhaseResponses(innovationRound.getInnovationPhases()))")
    InnovationRoundCreationResponse toInnovationRoundCreationResponse(
            InnovationRound innovationRound);

    @Mapping(target = "acedamicYear", source = "academicYear")
    InnovationRound toInnovationRound(InnovationRoundCreationRequest request);

    default List<InnovationPhaseResponse> toSortedPhaseResponses(Set<InnovationPhase> phases) {
        if (phases == null || phases.isEmpty()) {
            return Collections.emptyList();
        }
        return phases.stream()
                .sorted(
                        Comparator.comparing(
                                        InnovationPhase::getPhaseOrder,
                                        Comparator.nullsLast(Comparator.naturalOrder()))
                                .thenComparing(
                                        InnovationPhase::getStartDate,
                                        Comparator.nullsLast(Comparator.naturalOrder())))
                .map(
                        phase ->
                                new InnovationPhaseResponse(
                                        phase.getId(),
                                        phase.getName(),
                                        phase.getStartDate(),
                                        phase.getEndDate(),
                                        phase.getReviewCouncilLevel(),
                                        phase.getPhaseType(),
                                        phase.getDescription(),
                                        phase.getPhaseOrder(),
                                        phase.isDeadline(),
                                        phase.isDeadline(),
                                        phase.isAllowLateSubmission(),
                                        phase.getLateSubmissionUntil()))
                .toList();
    }
}
