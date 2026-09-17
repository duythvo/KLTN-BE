package fit.iuh.mapper;

import fit.iuh.dto.request.InnovationCreateRequest;
import fit.iuh.dto.response.innovation.InnovationListResponse;
import fit.iuh.dto.response.innovation.InnovationResponse;
import fit.iuh.dto.response.InnovationRoundResponse;
import fit.iuh.entity.Innovation;
import fit.iuh.entity.InnovationRound;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring"
        , uses = {CoInnovationMapper.class, AttachmentMapper.class})
public interface InnovationMapper {

    InnovationRoundResponse toInnovationRoundResponse(InnovationRound innovationRound);

    InnovationResponse toInnovationResponse(Innovation innovation);

    @Mapping(
            target = "user.getFullName()",
            source = "authorName"
    )
    @Mapping(
            target = "innovationRound.getInnovationRoundName()",
            source = "innovationRoundName"
    )
    @Mapping(
            target = "isCoAuthor",
            expression = "java(innovation.getCoInnovations() != null && !innovation.getCoInnovations().isEmpty())"
    )
    InnovationListResponse toInnovationListResponse(Innovation innovation);

    Innovation toInnovation(InnovationCreateRequest request);
}
