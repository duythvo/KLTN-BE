package fit.iuh.mapper;

import fit.iuh.dto.request.InnovationRoundCreationRequest;
import fit.iuh.dto.response.InnovationResponse;
import fit.iuh.dto.response.InnovationRoundCreationResponse;
import fit.iuh.dto.response.InnovationRoundResponse;
import fit.iuh.entity.Innovation;
import fit.iuh.entity.InnovationRound;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.Locale;

@Mapper(componentModel = "spring",
uses = {InnovationDecisionMapper.class,InnovationPhaseMapper.class})
public interface InnovationRoundMapper {

    @Mapping(
            target = "phaseCount",
            expression = "java(innovationRound.getInnovationPhases().size())"
    )
    @Mapping(
            target = "criteriaCount",
            expression = "java(innovationRound.getInnovationDecision().getScoringCriteria().size())"
    )
    InnovationRoundResponse toInnovationRoundResponse(InnovationRound innovationRound);


    InnovationRoundCreationResponse toInnovationRoundCreationResponse(InnovationRound innovationRound);


    InnovationRound toInnovationRound(InnovationRoundCreationRequest request);
}