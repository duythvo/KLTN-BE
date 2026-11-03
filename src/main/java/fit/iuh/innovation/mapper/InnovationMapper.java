package fit.iuh.innovation.mapper;

import fit.iuh.innovation.dto.response.innovation.InnovationResponse;
import fit.iuh.innovation.dto.response.InnovationRoundResponse;
import fit.iuh.innovation.entity.Innovation;
import fit.iuh.innovation.entity.InnovationRound;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface InnovationMapper {

    InnovationRoundResponse toInnovationRoundResponse(InnovationRound innovationRound);

    @org.mapstruct.Mapping(source = "innovationRound", target = "innovationRoundResponse")
    InnovationResponse toInnovationResponse(Innovation innovation);
}
