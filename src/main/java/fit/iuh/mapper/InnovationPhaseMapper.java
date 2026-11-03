package fit.iuh.mapper;

import fit.iuh.dto.request.innovation.InnovationPhaseRequest;
import fit.iuh.dto.response.InnovationPhaseResponse;
import fit.iuh.entity.InnovationPhase;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.Collection;
import java.util.List;

@Mapper(componentModel = "spring")
public interface InnovationPhaseMapper {
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "phaseType", source = "phaseTypeEnum")
    @Mapping(target = "phaseOrder", source = "phaseOrer")
    @Mapping(target = "isDeadline", source = "isDeadline")
    @Mapping(target = "innovationRound", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    @Mapping(target = "createdBy", ignore = true)
    @Mapping(target = "updatedBy", ignore = true)
    InnovationPhase toInnovationPhase(InnovationPhaseRequest request);

    List<InnovationPhase> toInnovationPhase(List<InnovationPhaseRequest> request);

    @Mapping(target = "deadline", source = "deadline")
    @Mapping(target = "isDeadline", source = "deadline")
    InnovationPhaseResponse toResponse(InnovationPhase entity);

    List<InnovationPhaseResponse> toResponseList(Collection<InnovationPhase> entities);
}
