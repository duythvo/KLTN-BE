package fit.iuh.innovation.service.form.marker;

import static org.junit.jupiter.api.Assertions.*;

import fit.iuh.innovation.dto.request.form.FieldSource;
import fit.iuh.innovation.entity.ScoringCriteria;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Mẫu 5 thư viện chọn tiêu chí theo tên (id tiêu chí khác nhau giữa các đợt). */
class CriterionByNameTest {
    private final List<ScoringCriteria> criteria =
            List.of(
                    ScoringCriteria.builder().id("c1").name("Tính mới của sáng kiến").build(),
                    ScoringCriteria.builder().id("c2").name("Tính khả thi").build(),
                    ScoringCriteria.builder().id("c3").name("Tính hiệu quả của sáng kiến").build());

    private static FieldSource byName(String name) {
        return new FieldSource(
                "score",
                "criterion",
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                Map.of("level", "TRUONG", "criterionName", name));
    }

    @Test
    void matchesCriterionNamesIgnoringCaseAndSuffix() {
        assertEquals("c1", TemplateSourceResolver.criterionId(byName("tính mới"), criteria));
        assertEquals(
                "c2",
                TemplateSourceResolver.criterionId(byName("Tính khả thi của sáng kiến"), criteria));
        assertEquals("c3", TemplateSourceResolver.criterionId(byName("TÍNH HIỆU QUẢ"), criteria));
        assertNull(TemplateSourceResolver.criterionId(byName("Tính thẩm mỹ"), criteria));
    }

    @Test
    void anExplicitIdWinsAndMustBelongToTheRound() {
        assertEquals(
                "c2",
                TemplateSourceResolver.criterionId(
                        new FieldSource(
                                "score", "criterion", null, null, null, null, null, null, "c2"),
                        criteria));
        assertNull(
                TemplateSourceResolver.criterionId(
                        new FieldSource(
                                "score", "criterion", null, null, null, null, null, null, "other"),
                        criteria));
    }
}
