package fit.iuh.innovation.repository.form;

import fit.iuh.innovation.entity.TemplateField;
import fit.iuh.innovation.entity.enums.TemplateFieldDataType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface TemplateFieldRepository extends JpaRepository<TemplateField, String> {

    /**
     * All fields for a template version, ordered for deterministic rendering.
     * Paragraph order first, then run order within each paragraph.
     */
    List<TemplateField> findByTemplateVersionIdOrderByParagraphIndexAscRunIndexAscStartOffsetAsc(
            String templateVersionId);

    /** Fields for a version by data type (e.g. all TABLE fields) */
    List<TemplateField> findByTemplateVersionIdAndDataType(
            String templateVersionId, TemplateFieldDataType dataType);

    /** Check for an existing field with the same key on this version */
    boolean existsByTemplateVersionIdAndFieldKey(String templateVersionId, String fieldKey);

    /** Delete all fields belonging to a specific template version */
    void deleteByTemplateVersionId(String templateVersionId);

    /**
     * Finds fields that overlap with the given run position.
     * Used to prevent two fields from claiming the same characters in a run.
     */
    List<TemplateField> findByTemplateVersionIdAndParagraphIndexAndRunIndex(
            String templateVersionId, int paragraphIndex, int runIndex);
}
