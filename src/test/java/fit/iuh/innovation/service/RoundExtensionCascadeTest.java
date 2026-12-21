package fit.iuh.innovation.service;

import static org.junit.jupiter.api.Assertions.*;

import fit.iuh.innovation.dto.request.innovation.InnovationPhaseRequest;
import fit.iuh.innovation.entity.InnovationPhase;
import fit.iuh.innovation.entity.enums.PhaseTypeEnum;
import fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum;
import fit.iuh.innovation.service.innovation.impl.InnovationRoundServiceImpl;
import fit.iuh.innovation.service.innovation.support.InnovationSchedule;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Date;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * QLKH kéo dài một giai đoạn làm chồng lên giai đoạn sau chưa bắt đầu: giai đoạn sau dời lùi theo,
 * giữ độ dài (2026-12-15).
 */
class RoundExtensionCascadeTest {
    private static Date d(String day) {
        return Date.from(Instant.parse(day + "T00:00:00Z"));
    }

    private static LocalDate day(Date d) {
        return InnovationSchedule.day(d);
    }

    private static InnovationPhaseRequest req(
            String start, String end, int order, PhaseTypeEnum type, ReviewCouncilLevelEnum level) {
        return new InnovationPhaseRequest(
                "GĐ " + order, type, d(start), d(end), "", level, order, false, false);
    }

    private static InnovationPhase phase(InnovationPhaseRequest r) {
        var p = new InnovationPhase();
        p.setStartDate(r.startDate());
        p.setEndDate(r.endDate());
        p.setPhaseType(r.phaseTypeEnum());
        return p;
    }

    private final List<InnovationPhaseRequest> before =
            List.of(
                    req("2026-12-01", "2026-12-10", 1, PhaseTypeEnum.SUBMISSION, null),
                    req(
                            "2026-12-11",
                            "2026-12-20",
                            2,
                            PhaseTypeEnum.SCORING,
                            ReviewCouncilLevelEnum.KHOA),
                    req(
                            "2026-12-21",
                            "2026-12-25",
                            3,
                            PhaseTypeEnum.SCORING,
                            ReviewCouncilLevelEnum.TRUONG),
                    req("2026-12-26", "2026-12-31", 4, PhaseTypeEnum.ANNOUNCEMENT, null));
    private final List<InnovationPhase> current =
            before.stream().map(RoundExtensionCascadeTest::phase).toList();

    @Test
    void extendingFacultyScoringPushesSchoolScoringAndAnnouncement() {
        var asked = new java.util.ArrayList<>(before);
        asked.set(
                1,
                req(
                        "2026-12-11",
                        "2026-12-23",
                        2,
                        PhaseTypeEnum.SCORING,
                        ReviewCouncilLevelEnum.KHOA)); // +3 ngày
        var out =
                InnovationRoundServiceImpl.cascadeNotStarted(
                        current, asked, LocalDate.parse("2026-12-15"));
        assertEquals(LocalDate.parse("2026-12-24"), day(out.get(2).startDate()));
        assertEquals(LocalDate.parse("2026-12-28"), day(out.get(2).endDate()), "giữ độ dài 5 ngày");
        assertEquals(LocalDate.parse("2026-12-29"), day(out.get(3).startDate()));
        assertEquals(LocalDate.parse("2027-01-03"), day(out.get(3).endDate()));
    }

    @Test
    void noOverlapNothingMoves() {
        var out =
                InnovationRoundServiceImpl.cascadeNotStarted(
                        current, before, LocalDate.parse("2026-12-15"));
        assertEquals(before, out);
    }

    @Test
    void aStartedPhaseIsNeverMoved() {
        var asked = new java.util.ArrayList<>(before);
        asked.set(
                1,
                req(
                        "2026-12-11",
                        "2026-12-23",
                        2,
                        PhaseTypeEnum.SCORING,
                        ReviewCouncilLevelEnum.KHOA));
        var out =
                InnovationRoundServiceImpl.cascadeNotStarted(
                        current, asked, LocalDate.parse("2026-12-22")); // Chấm Trường đã bắt đầu
        assertEquals(LocalDate.parse("2026-12-21"), day(out.get(2).startDate()));
    }
}
