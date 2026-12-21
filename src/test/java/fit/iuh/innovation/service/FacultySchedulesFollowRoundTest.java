package fit.iuh.innovation.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import fit.iuh.innovation.entity.Council;
import fit.iuh.innovation.entity.DepartmentRoundSchedule;
import fit.iuh.innovation.entity.InnovationRound;
import fit.iuh.innovation.entity.enums.CouncilStatus;
import fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum;
import fit.iuh.innovation.repository.council.CouncilRepository;
import fit.iuh.innovation.service.innovation.impl.InnovationRoundServiceImpl;
import fit.iuh.innovation.service.innovation.support.InnovationSchedule;
import fit.iuh.shared.entity.Department;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

/**
 * QLKH đổi hết Chấm cấp Khoa của đợt: lịch riêng của khoa và hội đồng khoa đi theo (2026-12-15).
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class FacultySchedulesFollowRoundTest {
    @Mock CouncilRepository councils;
    @InjectMocks InnovationRoundServiceImpl service;

    private final LocalDate oldEnd = LocalDate.parse("2026-12-31"),
            newEnd = LocalDate.parse("2027-01-10");
    private final Department a = Department.builder().id("a").build(),
            b = Department.builder().id("b").build();
    private InnovationRound round;
    private DepartmentRoundSchedule following, earlier;
    private Council councilA;

    private DepartmentRoundSchedule schedule(
            InnovationRound r, Department d, String subEnd, String scoreStart, String scoreEnd) {
        return DepartmentRoundSchedule.builder()
                .innovationRound(r)
                .department(d)
                .submissionStart(LocalDate.parse("2026-12-01"))
                .submissionEnd(LocalDate.parse(subEnd))
                .scoringStart(LocalDate.parse(scoreStart))
                .scoringEnd(LocalDate.parse(scoreEnd))
                .build();
    }

    private void setUp() {
        round = InnovationRound.builder().id("r").build();
        following = schedule(round, a, "2026-12-20", "2026-12-21", "2026-12-31");
        earlier = schedule(round, b, "2026-12-15", "2026-12-16", "2026-12-25");
        round.getDepartmentSchedules().addAll(List.of(following, earlier));
        councilA =
                Council.builder()
                        .department(a)
                        .reviewCouncilLevelEnum(ReviewCouncilLevelEnum.KHOA)
                        .status(CouncilStatus.IN_PROGRESS)
                        .build();
        when(councils.findByInnovationRound_IdAndStatusIn(eq("r"), anyCollection()))
                .thenReturn(List.of(councilA));
    }

    @Test
    void extendingMovesFacultiesThatEndedWithTheRoundAndTheirCouncils() {
        setUp();
        service.followFacultySchedules(round, oldEnd, newEnd);
        assertEquals(newEnd, following.getScoringEnd());
        assertEquals(
                LocalDate.parse("2026-12-25"),
                earlier.getScoringEnd(),
                "khoa tự đặt sớm hơn: giữ nguyên");
        assertEquals(newEnd, InnovationSchedule.day(councilA.getEndDate()));
    }

    @Test
    void closingEarlyPullsEveryFacultyBackIntoTheFrame() {
        setUp();
        var cut = LocalDate.parse("2026-12-18");
        service.followFacultySchedules(round, oldEnd, cut);
        for (var s : List.of(following, earlier)) {
            assertFalse(s.getScoringEnd().isAfter(cut));
            assertFalse(s.getSubmissionEnd().isAfter(cut));
            assertFalse(s.getScoringStart().isAfter(s.getScoringEnd()));
        }
        assertEquals(cut, InnovationSchedule.day(councilA.getEndDate()));
    }
}
