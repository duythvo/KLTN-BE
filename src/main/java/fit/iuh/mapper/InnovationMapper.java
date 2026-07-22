package fit.iuh.mapper;

import fit.iuh.dto.response.InnovationResponse;
import fit.iuh.dto.response.InnovationRoundResponse;
import fit.iuh.entity.Innovation;
import fit.iuh.entity.InnovationRound;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface InnovationMapper {

    InnovationRoundResponse toInnovationRoundResponse(InnovationRound innovationRound);

    @org.mapstruct.Mapping(source = "innovationRound", target = "innovationRoundResponse")
    InnovationResponse toInnovationResponse(Innovation innovation);
}
