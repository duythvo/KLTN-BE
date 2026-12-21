package fit.iuh.innovation.mapper;

import fit.iuh.innovation.dto.response.InnovationRoundResponse;
import fit.iuh.innovation.dto.response.innovation.InnovationResponse;
import fit.iuh.innovation.entity.Innovation;
import fit.iuh.innovation.entity.InnovationRound;
import org.mapstruct.Mapper;

/** MapStruct: chuyển sáng kiến và đợt sang response. */
@Mapper(componentModel = "spring")
public interface InnovationMapper {

    // cột trong entity viết là acedamicYear;
    // thiếu dòng này thì năm học của đợt trống trong mọi danh sách sáng kiến
    @org.mapstruct.Mapping(source = "acedamicYear", target = "academicYear")
    InnovationRoundResponse toInnovationRoundResponse(InnovationRound innovationRound);

    @org.mapstruct.Mapping(source = "innovationRound", target = "innovationRoundResponse")
    @org.mapstruct.Mapping(source = "score", target = "isScore")
    @org.mapstruct.Mapping(source = "coInnovation", target = "coInnovations")
    @org.mapstruct.Mapping(source = "user.id", target = "authorId")
    @org.mapstruct.Mapping(source = "user.fullName", target = "authorName")
    @org.mapstruct.Mapping(source = "user.email", target = "authorEmail")
    @org.mapstruct.Mapping(source = "user.department.departmentName", target = "departmentName")
    @org.mapstruct.Mapping(source = "recognitionDecision.id", target = "recognitionDecisionId")
    @org.mapstruct.Mapping(
            source = "recognitionDecision.decisionNumber",
            target = "recognitionDecisionNumber")
    @org.mapstruct.Mapping(
            source = "recognitionDecision.issuedDate",
            target = "recognitionIssuedDate")
    InnovationResponse toInnovationResponse(Innovation innovation);

    @org.mapstruct.Mapping(source = "user.id", target = "userId")
    fit.iuh.innovation.dto.request.innovation.InnovationCoInnovationRequest toCoAuthor(
            fit.iuh.innovation.entity.CoInnovation author);
}
