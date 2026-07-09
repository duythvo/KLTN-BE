package fit.iuh.mapper;

import fit.iuh.dto.request.ScoringCriteriaRequest;
import fit.iuh.entity.ScoringCriteria;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

@Mapper(componentModel = "spring",
uses = SubCriteriaMapper.class)
public interface ScoringCriteriaMapper {
    @Mapping(
            target = "subCriteria",
            source = "subCriteriaRequests"
    )
    ScoringCriteria toScoringCriteria(ScoringCriteriaRequest request);
}
