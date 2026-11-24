package fit.iuh.evaluation.template;

import fit.iuh.innovation.dto.request.form.MarkerFieldSchema;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Quy tắc biến nào thành ô nhập "Thông tin bổ sung" (deploy_v6). */
class EesInputFieldServiceTest {

    private static MarkerFieldSchema text(String name) {
        return new MarkerFieldSchema(name, name, "text", true, null, null, null, null, null, null, null, null,
                null, null, null, null, null);
    }

    @Test
    void unknownPlainVariableBecomesInput() {
        assertTrue(EesInputFieldService.isInput(text("so_gio_nckh"), Set.of("fullname")));
    }

    @Test
    void knownPageVariableIsNotInput() {
        // so tên không phân biệt hoa thường / "_" như khi điền mẫu
        assertFalse(EesInputFieldService.isInput(text("full_Name"), Set.of(EesInputFieldService.norm("fullName"))));
    }

    @Test
    void leaderAndSchoolPartsAreNeverInputs() {
        assertFalse(EesInputFieldService.isInput(text("schoolCommentExtra"), Set.of()));
        assertFalse(EesInputFieldService.isInput(text("leader_note"), Set.of()));
        assertFalse(EesInputFieldService.isInput(text("bgh_score"), Set.of()));
    }

    @Test
    void signatureFieldIsNotInput() {
        var sig = new MarkerFieldSchema("chu_ky", "Chữ ký", "signature", false, null, null, null, null, null, null, null, null,
                null, null, null, null, null);
        assertFalse(EesInputFieldService.isInput(sig, Set.of()));
    }
}
