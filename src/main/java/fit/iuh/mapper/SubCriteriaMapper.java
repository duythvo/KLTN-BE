package fit.iuh.mapper;

import fit.iuh.dto.request.innovation.SubCriteriaReqquest;
import fit.iuh.dto.response.SubCriteriaResponse;
import fit.iuh.entity.SubCriteria;
import org.mapstruct.Mapper;

import java.util.Collection;
import java.util.List;

@Mapper(componentModel = "spring")
public interface SubCriteriaMapper {
    SubCriteria toSubCriteria(SubCriteriaReqquest reqquest);

    SubCriteriaResponse toResponse(SubCriteria entity);

    List<SubCriteriaResponse> toResponseList(Collection<SubCriteria> entities);
}
