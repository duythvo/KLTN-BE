package fit.iuh.mapper;

import fit.iuh.dto.request.PermissionRequest;
import fit.iuh.dto.response.InnovationResponse;
import fit.iuh.dto.response.InnovationRoundResponse;
import fit.iuh.dto.response.PermissionResponse;
import fit.iuh.entity.Innovation;
import fit.iuh.entity.InnovationRound;
import fit.iuh.entity.Permission;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface InnovationMapper {

    InnovationRoundResponse toInnovationRoundResponse(InnovationRound innovationRound);

    InnovationResponse toInnovationResponse(Innovation innovation);
}
