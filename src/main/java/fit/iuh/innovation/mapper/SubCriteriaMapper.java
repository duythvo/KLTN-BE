package fit.iuh.innovation.mapper;

import fit.iuh.innovation.dto.request.innovation.SubCriteriaReqquest;
import fit.iuh.innovation.dto.response.SubCriteriaResponse;
import fit.iuh.innovation.entity.SubCriteria;
import java.util.Collection;
import java.util.List;
import org.mapstruct.Mapper;

/** MapStruct: chuyển mục con của tiêu chí giữa entity và DTO. */
@Mapper(componentModel = "spring")
public interface SubCriteriaMapper {
    SubCriteria toSubCriteria(SubCriteriaReqquest reqquest);

    SubCriteriaResponse toResponse(SubCriteria entity);

    List<SubCriteriaResponse> toResponseList(Collection<SubCriteria> entities);
}
