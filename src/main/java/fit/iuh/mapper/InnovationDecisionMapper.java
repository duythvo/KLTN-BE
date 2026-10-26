package fit.iuh.mapper;

import fit.iuh.dto.request.innovation.InnovationDecisionRequest;
import fit.iuh.dto.response.InnovationDecisionResponse;
import fit.iuh.entity.InnovationDecision;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring", uses = ScoringCriteriaMapper.class)
public interface InnovationDecisionMapper {

    @Mapping(target = "innovation_decision_id", source = "id")
    InnovationDecisionResponse toResponse(InnovationDecision entity);

    @Mapping(
            target = "scoringCriteria",
            source = "scoringCriteriaRequests"
    )
    InnovationDecision toInnovationDecision(InnovationDecisionRequest request);

}