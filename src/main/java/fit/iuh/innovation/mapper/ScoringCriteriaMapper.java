package fit.iuh.innovation.mapper;

import fit.iuh.innovation.dto.request.innovation.ScoringCriteriaRequest;
import fit.iuh.innovation.dto.response.ScoringCriteriaResponse;
import fit.iuh.innovation.dto.response.SubCriteriaResponse;
import fit.iuh.innovation.entity.ScoringCriteria;
import fit.iuh.innovation.entity.SubCriteria;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/** MapStruct: chuyển tiêu chí chấm giữa entity và DTO. */
@Mapper(componentModel = "spring")
public interface ScoringCriteriaMapper {
    @Mapping(target = "subCriteria", source = "subCriteriaRequests")
    ScoringCriteria toScoringCriteria(ScoringCriteriaRequest request);

    List<ScoringCriteria> toScoringCriteria(List<ScoringCriteriaRequest> requests);

    @Mapping(
            target = "subCriteria",
            expression = "java(toSortedSubCriteriaResponses(entity.getSubCriteria()))")
    ScoringCriteriaResponse toResponse(ScoringCriteria entity);

    default List<ScoringCriteriaResponse> toResponseList(Collection<ScoringCriteria> entities) {
        return entities == null
                ? List.of()
                : entities.stream()
                        .sorted(
                                Comparator.comparing(
                                                ScoringCriteria::getSortOrder,
                                                Comparator.nullsLast(Integer::compareTo))
                                        .thenComparing(ScoringCriteria::getName))
                        .map(this::toResponse)
                        .toList();
    }

    default List<SubCriteriaResponse> toSortedSubCriteriaResponses(
            Collection<SubCriteria> subCriteria) {
        if (subCriteria == null || subCriteria.isEmpty()) {
            return Collections.emptyList();
        }
        return subCriteria.stream()
                .sorted(
                        Comparator.comparing(
                                        SubCriteria::getSortOrder,
                                        Comparator.nullsLast(Comparator.naturalOrder()))
                                .thenComparing(
                                        SubCriteria::getName,
                                        Comparator.nullsLast(Comparator.naturalOrder())))
                .map(sc -> new SubCriteriaResponse(sc.getId(), sc.getName(), sc.getMaxScore()))
                .toList();
    }
}
