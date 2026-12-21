package fit.iuh.innovation.mapper;

import fit.iuh.innovation.dto.request.innovation.InnovationDecisionRequest;
import fit.iuh.innovation.dto.response.InnovationDecisionResponse;
import fit.iuh.innovation.entity.InnovationDecision;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/** MapStruct: chuyển quyết định / bộ quy tắc chấm giữa entity và DTO. */
@Mapper(componentModel = "spring", uses = ScoringCriteriaMapper.class)
public interface InnovationDecisionMapper {

    @Mapping(target = "innovation_decision_id", source = "id")
    InnovationDecisionResponse toResponse(InnovationDecision entity);

    @Mapping(target = "scoringCriteria", source = "scoringCriteriaRequests")
    InnovationDecision toInnovationDecision(InnovationDecisionRequest request);
}
