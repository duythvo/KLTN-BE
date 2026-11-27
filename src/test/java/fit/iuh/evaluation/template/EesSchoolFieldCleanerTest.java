package fit.iuh.evaluation.template;

import fit.iuh.innovation.dto.request.form.MarkerFieldSchema;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Nhận diện biến cấp Trường / BGH cần bỏ khỏi mẫu (tên khoá, mã tiếng Việt từ danh mục, ô ký của Nhà trường). */
class EesSchoolFieldCleanerTest {

    private static MarkerFieldSchema field(String name, MarkerFieldSchema.Signer signer) {
        return new MarkerFieldSchema(name, name, "text", false, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, signer, null, null);
    }

    private final Set<String> school = Set.of(EesSchoolFieldCleaner.norm("ck_nha_truong"), EesSchoolFieldCleaner.norm("i_1_bgh"),
            EesSchoolFieldCleaner.norm("i_1_gc"), EesSchoolFieldCleaner.norm("si1"));

    @Test
    void schoolVariablesAreRemoved() {
        assertTrue(EesSchoolFieldCleaner.isSchool(field("schoolSignature", null), school));
        assertTrue(EesSchoolFieldCleaner.isSchool(field("ck_nha_truong", null), school));
        assertTrue(EesSchoolFieldCleaner.isSchool(field("I_1_BGH", null), school));
        assertTrue(EesSchoolFieldCleaner.isSchool(field("i_1_gc", null), school));
    }

    @Test
    void schoolSignerIsRemovedWhateverItsName() {
        assertTrue(EesSchoolFieldCleaner.isSchool(field("chu_ky_tham_quyen", new MarkerFieldSchema.Signer("SCHOOL_ROLE", null, 3)), school));
    }

    @Test
    void unitVariablesStay() {
        assertFalse(EesSchoolFieldCleaner.isSchool(field("i_1_dv", null), school));
        assertFalse(EesSchoolFieldCleaner.isSchool(field("leaderSignature", new MarkerFieldSchema.Signer("UNIT_ROLE", "QUAN_TRI_VIEN_KHOA", 2)), school));
    }
}
