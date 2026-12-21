package fit.iuh.innovation.service.form.marker;

import static org.junit.jupiter.api.Assertions.*;

import fit.iuh.innovation.dto.request.form.FieldSource;
import fit.iuh.innovation.entity.InnovationRound;
import fit.iuh.innovation.entity.ScoringCriteria;
import fit.iuh.innovation.entity.enums.InnovationRoundStatus;
import fit.iuh.innovation.service.form.support.TemplateModuleAccess;
import fit.iuh.innovation.service.form.support.TemplateRoundGuard;
import fit.iuh.shared.exception.MarkerTemplateValidationException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Mẫu 3 (biên bản họp đơn vị) và điểm từng tiêu chí của Mẫu 5. */
class UnitMinutesRulesTest {
    private static ScoringCriteria criterion(String id, String name, int order) {
        return ScoringCriteria.builder().id(id).name(name).sortOrder(order).build();
    }

    private static FieldSource byName(String name, String index) {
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
                index == null
                        ? Map.of("level", "TRUONG", "criterionName", name)
                        : Map.of(
                                "level", "TRUONG", "criterionName", name, "criterionIndex", index));
    }

    @Test
    void criterionIsMatchedByNameThenByPosition() {
        var criteria =
                List.of(
                        criterion("c2", "Khả năng áp dụng", 2),
                        criterion("c1", "Tính mới, tính sáng tạo", 1),
                        criterion("c3", "Hiệu quả mang lại", 3));
        assertEquals(
                "c1",
                TemplateSourceResolver.criterionId(
                        byName("Tính mới", "3"), criteria)); // tên khớp thắng thứ tự
        assertEquals(
                "c2",
                TemplateSourceResolver.criterionId(
                        byName("Tính khả thi", "2"), criteria)); // tên lệch: theo thứ tự
        assertNull(TemplateSourceResolver.criterionId(byName("Tính khả thi", null), criteria));
        assertNull(TemplateSourceResolver.criterionId(byName("Tính khả thi", "9"), criteria));
    }

    @Test
    void unitMinutesTemplateCanBeAddedWhileTheRoundRuns() {
        var active =
                InnovationRound.builder()
                        .innovationRoundStatus(InnovationRoundStatus.ACTIVE)
                        .build();
        assertDoesNotThrow(() -> TemplateRoundGuard.requireEditable(active, "MAU_3"));
        assertThrows(
                MarkerTemplateValidationException.class,
                () -> TemplateRoundGuard.requireEditable(active, "MAU_1"));
    }

    @Test
    void systemModeOnlyLastsForTheJob() {
        org.springframework.security.core.context.SecurityContextHolder.clearContext();
        assertFalse(TemplateModuleAccess.canManage("MAU_3"));
        assertTrue(TemplateModuleAccess.asSystem(() -> TemplateModuleAccess.canManage("MAU_3")));
        assertFalse(TemplateModuleAccess.canManage("MAU_3"));
    }
}
