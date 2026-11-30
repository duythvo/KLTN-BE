package fit.iuh.evaluation.council;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SchoolCouncilRuleTest {

    @Test
    void approvesAtHalfOrMoreOfBallotsCastAndRejectsWithoutBallots() {
        assertTrue(SchoolCouncilServiceImpl.approved(1, 0));   // 1/1 = 100%
        assertTrue(SchoolCouncilServiceImpl.approved(2, 2));   // 50% → duyệt
        assertFalse(SchoolCouncilServiceImpl.approved(1, 2));  // 33%
        assertFalse(SchoolCouncilServiceImpl.approved(0, 0));  // 0 phiếu → Trường từ chối
    }
}
