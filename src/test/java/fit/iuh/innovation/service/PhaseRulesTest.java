package fit.iuh.innovation.service;

import static org.junit.jupiter.api.Assertions.*;

import fit.iuh.innovation.dto.request.innovation.InnovationPhaseRequest;
import fit.iuh.innovation.entity.InnovationPhase;
import fit.iuh.innovation.entity.InnovationRound;
import fit.iuh.innovation.entity.enums.InnovationRoundStatus;
import fit.iuh.innovation.entity.enums.PhaseTypeEnum;
import fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum;
import fit.iuh.innovation.service.innovation.support.InnovationSchedule;
import fit.iuh.shared.exception.AppException;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;
import org.junit.jupiter.api.Test;

/** Mỗi loại giai đoạn chỉ một lần; bài đã nộp sửa được đến hết hạn nộp (không tính nộp trễ). */
class PhaseRulesTest {
    static Date d(String s) {
        return Date.from(LocalDate.parse(s).atStartOfDay(ZoneOffset.UTC).toInstant());
    }

    static InnovationPhaseRequest req(String n, PhaseTypeEnum t, ReviewCouncilLevelEnum l, int o) {
        return new InnovationPhaseRequest(
                n, t, d("2026-12-01"), d("2026-12-02"), "", l, o, false, false);
    }

    static InnovationPhase phase(
            PhaseTypeEnum t, ReviewCouncilLevelEnum l, String a, String b, int o, boolean late) {
        var p = new InnovationPhase();
        p.setPhaseType(t);
        p.setReviewCouncilLevel(l);
        p.setStartDate(d(a));
        p.setEndDate(d(b));
        p.setPhaseOrder(o);
        p.setName("p" + o);
        p.setAllowLateSubmission(late);
        return p;
    }

    @Test
    void distinctPhasesPassAndDuplicatesAreRejected() {
        assertDoesNotThrow(
                () ->
                        InnovationSchedule.requireDistinctPhases(
                                List.of(
                                        req("Nộp", PhaseTypeEnum.SUBMISSION, null, 1),
                                        req(
                                                "Chấm K",
                                                PhaseTypeEnum.SCORING,
                                                ReviewCouncilLevelEnum.KHOA,
                                                2),
                                        req(
                                                "Chấm T",
                                                PhaseTypeEnum.SCORING,
                                                ReviewCouncilLevelEnum.TRUONG,
                                                3),
                                        req("Công bố", PhaseTypeEnum.ANNOUNCEMENT, null, 4))));
        assertThrows(
                AppException.class,
                () ->
                        InnovationSchedule.requireDistinctPhases(
                                List.of(
                                        req("Nộp 1", PhaseTypeEnum.SUBMISSION, null, 1),
                                        req("Nộp 2", PhaseTypeEnum.SUBMISSION, null, 2))));
        assertThrows(
                AppException.class,
                () ->
                        InnovationSchedule.requireDistinctPhases(
                                List.of(
                                        req(
                                                "Chấm 1",
                                                PhaseTypeEnum.SCORING,
                                                ReviewCouncilLevelEnum.KHOA,
                                                1),
                                        req(
                                                "Chấm 2",
                                                PhaseTypeEnum.SCORING,
                                                ReviewCouncilLevelEnum.KHOA,
                                                2))));
    }

    @Test
    void submittedIsEditableOnlyBeforeTheSubmissionEnd() {
        var r = new InnovationRound();
        r.setInnovationRoundStatus(InnovationRoundStatus.ACTIVE);
        r.setStartDate(d("2026-12-01"));
        r.setEndDate(d("2026-12-31"));
        r.setInnovationPhases(
                new HashSet<>(
                        List.of(
                                phase(
                                        PhaseTypeEnum.SUBMISSION,
                                        null,
                                        "2026-12-01",
                                        "2026-12-10",
                                        1,
                                        true),
                                phase(
                                        PhaseTypeEnum.SCORING,
                                        ReviewCouncilLevelEnum.KHOA,
                                        "2026-12-14",
                                        "2026-12-20",
                                        2,
                                        false),
                                phase(
                                        PhaseTypeEnum.SCORING,
                                        ReviewCouncilLevelEnum.TRUONG,
                                        "2026-12-21",
                                        "2026-12-26",
                                        3,
                                        false),
                                phase(
                                        PhaseTypeEnum.ANNOUNCEMENT,
                                        null,
                                        "2026-12-27",
                                        "2026-12-31",
                                        4,
                                        false))));
        assertTrue(
                InnovationSchedule.beforeSubmissionDeadline(
                        r, null, LocalDate.parse("2026-12-10")));
        assertTrue(
                InnovationSchedule.canSubmit(r, null, LocalDate.parse("2026-12-12")),
                "nộp trễ vẫn nộp được");
        assertFalse(
                InnovationSchedule.beforeSubmissionDeadline(r, null, LocalDate.parse("2026-12-12")),
                "nộp trễ thì không sửa bài đã nộp");
        assertFalse(
                InnovationSchedule.beforeSubmissionDeadline(
                        r, null, LocalDate.parse("2026-12-15")));
    }
}
