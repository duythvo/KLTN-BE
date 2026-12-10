package fit.iuh.innovation.mapper;
import fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum;
import fit.iuh.shared.entity.Role;
import fit.iuh.shared.entity.Department;
import fit.iuh.shared.entity.User;

import fit.iuh.innovation.dto.response.council.CouncilInnovationResponse;
import fit.iuh.innovation.dto.response.council.CouncilMemberResponse;
import fit.iuh.innovation.dto.response.council.CouncilResponse;
import fit.iuh.innovation.entity.Council;
import fit.iuh.innovation.entity.CouncilInnovation;
import fit.iuh.innovation.entity.CouncilMember;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;

import java.util.List;

@Mapper(componentModel = "spring")
public interface CouncilMapper {

    @Mapping(target = "reviewCouncilLevel", source = "reviewCouncilLevelEnum")
    @Mapping(target = "progress", ignore = true)
    @Mapping(target = "departmentId", source = "department.id")
    @Mapping(target = "departmentName", source = "department.departmentName")
    @Mapping(target = "roundId", source = "innovationRound.id")
    @Mapping(target = "roundName", source = "innovationRound.name")
    @Mapping(target = "members", source = "councilMembers")
    @Mapping(target = "assignedInnovationsCount", source = "councilInnovations", qualifiedByName = "countInnovations")
    CouncilResponse toCouncilResponse(Council council);

    List<CouncilResponse> toCouncilResponseList(List<Council> councils);

    @Mapping(target = "userId", source = "user.id")
    @Mapping(target = "personalId", source = "user.personalId")
    @Mapping(target = "fullName", source = "user.fullName")
    @Mapping(target = "email", source = "user.email")
    @Mapping(target = "role", source = "role")
    @Mapping(target = "departmentName", source = "user.department.departmentName")
    CouncilMemberResponse toCouncilMemberResponse(CouncilMember member);

    List<CouncilMemberResponse> toCouncilMemberResponseList(List<CouncilMember> members);

    @Mapping(target = "id", source = "id")
    @Mapping(target = "innovationId", source = "innovation.id")
    @Mapping(target = "innovationName", source = "innovation.innovationName")
    @Mapping(target = "status", source = "innovation.status")
    @Mapping(target = "isScore", source = "innovation.score")
    @Mapping(target = "coAuthorCount", expression = "java(councilInnovation.getInnovation().getCoInnovation() == null ? 0 : councilInnovation.getInnovation().getCoInnovation().size())")
    @Mapping(target = "authorName", source = "innovation.user.fullName")
    @Mapping(target = "departmentName", source = "innovation.user.department.departmentName")
    @Mapping(target = "assignedAt", source = "assignedAt")
    @Mapping(target = "assignedBy", source = "assignedBy")
    @Mapping(target = "averageScore", ignore = true)
    @Mapping(target = "scoreCount", ignore = true)
    @Mapping(target = "eligibleMemberCount", ignore = true)
    @Mapping(target = "canScore", ignore = true)
    @Mapping(target = "ownScoreId", ignore = true)
    @Mapping(target = "pendingDeviations", ignore = true)
    CouncilInnovationResponse toCouncilInnovationResponse(CouncilInnovation councilInnovation);

    List<CouncilInnovationResponse> toCouncilInnovationResponseList(List<CouncilInnovation> councilInnovations);

    @Named("countInnovations")
    default int countInnovations(java.util.Set<CouncilInnovation> councilInnovations) {
        return councilInnovations == null ? 0 : councilInnovations.size();
    }
}
