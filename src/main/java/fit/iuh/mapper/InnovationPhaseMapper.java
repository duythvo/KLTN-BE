package fit.iuh.mapper;

import fit.iuh.dto.request.InnovationPhaseRequest;
import fit.iuh.entity.InnovationPhase;
import org.mapstruct.Mapper;

import java.util.List;

@Mapper(componentModel = "spring",
uses = InnovationRoundMapper.class)
public interface InnovationPhaseMapper {
    List<InnovationPhase> toInnovationPhase(List<InnovationPhaseRequest> request);
}
