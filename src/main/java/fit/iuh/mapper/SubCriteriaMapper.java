package fit.iuh.mapper;

import fit.iuh.dto.request.SubCriteriaReqquest;
import fit.iuh.entity.SubCriteria;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

@Mapper(componentModel = "spring",
uses = ScoringCriteriaMapper.class)
public interface SubCriteriaMapper {
    SubCriteria toSubCriteria(SubCriteriaReqquest reqquest);
}
