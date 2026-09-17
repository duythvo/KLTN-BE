package fit.iuh.mapper;

import fit.iuh.dto.request.innovation.SubCriteriaReqquest;
import fit.iuh.entity.SubCriteria;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring",
uses = ScoringCriteriaMapper.class)
public interface SubCriteriaMapper {
    SubCriteria toSubCriteria(SubCriteriaReqquest reqquest);
}
