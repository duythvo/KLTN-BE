package fit.iuh.evaluation.storage;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Key file hồ sơ đơn vị: chỉ nhận key hệ thống cấp cho đúng đơn vị (regex từng viết sai → mọi lần nộp có file đều lỗi). */
class DossierScanKeyTest {

    private static final String DEPT = "5ae02ed8-5bec-49eb-934f-5a13f7c7eeba";
    private static final String KEY = "evaluations/p1/dossier-scans/" + DEPT + "/0f8fad5b-d9cb-469f-a165-70867728950e_01_ToTrinh_CNTT.docx";

    @Test
    void acceptsOwnDepartmentKey() {
        assertTrue(EvaluationFileStorage.isDossierScanKey(KEY, DEPT));
        assertEquals(DEPT, EvaluationFileStorage.dossierScanDepartment(KEY));
    }

    @Test
    void rejectsOtherDepartmentOrTraversal() {
        assertFalse(EvaluationFileStorage.isDossierScanKey(KEY, "other-dept"));
        assertFalse(EvaluationFileStorage.isDossierScanKey(KEY.replace("_01_", "_../"), DEPT));
        assertFalse(EvaluationFileStorage.isDossierScanKey(KEY + "/x", DEPT));
        assertNull(EvaluationFileStorage.dossierScanDepartment("evaluations/p1/other/" + DEPT + "/x.docx"));
    }
}
