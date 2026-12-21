package fit.iuh.innovation.service;

import static fit.iuh.innovation.service.InnovationRoundTestFixtures.date;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import fit.iuh.innovation.dto.request.innovation.*;
import fit.iuh.innovation.entity.*;
import fit.iuh.innovation.entity.enums.*;
import fit.iuh.innovation.mapper.*;
import fit.iuh.innovation.repository.council.CouncilRepository;
import fit.iuh.innovation.repository.innovation.*;
import fit.iuh.innovation.service.form.support.TemplateRoundGuard;
import fit.iuh.innovation.service.innovation.impl.InnovationRoundLifecycleServiceImpl;
import fit.iuh.innovation.service.innovation.impl.InnovationRoundServiceImpl;
import fit.iuh.innovation.service.innovation.support.InnovationSchedule;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.MarkerTemplateValidationException;
import java.time.LocalDate;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;

/** Extending ACTIVE rounds, automatic publication/completion and the template round guard. */
@ExtendWith(MockitoExtension.class)
class InnovationRoundWorkflowFixesTest {
    @Mock InnovationRoundRepository rounds;
    @Mock InnovationPhaseRepository phases;
    @Mock InnovationRoundMapper mapper;
    @Mock CouncilRepository councils;
    @Mock InnovationRepository innovations;
    @InjectMocks InnovationRoundServiceImpl service;

    static List<InnovationPhase> sorted(InnovationRound round) {
        return round.getInnovationPhases().stream()
                .sorted(Comparator.comparing(InnovationPhase::getPhaseOrder))
                .toList();
    }

    static InnovationPhaseRequest request(InnovationPhase p, Date start, Date end) {
        return new InnovationPhaseRequest(
                p.getName(),
                p.getPhaseType(),
                start,
                end,
                p.getDescription(),
                p.getReviewCouncilLevel(),
                p.getPhaseOrder(),
                p.isDeadline(),
                p.isAllowLateSubmission());
    }

    static LocalDate day(Date d) {
        return InnovationSchedule.day(d);
    }

    /**
     * accepting(): submission running (started 2 days ago), scoring and announcement not started
     * yet.
     */
    InnovationRound active() {
        var round = InnovationRoundTestFixtures.accepting();
        lenient().when(rounds.findById(round.getId())).thenReturn(Optional.of(round));
        lenient()
                .when(phases.findByInnovationRound_Id(round.getId()))
                .thenReturn(new ArrayList<>(sorted(round)));
        lenient().when(rounds.save(round)).thenReturn(round);
        return round;
    }

    @Test
    void activeRoundCanBeExtendedAndFuturePhasesPostponed() {
        var round = active();
        var p = sorted(round);
        var sub = p.get(0);
        var scoring = p.get(1);
        var ann = p.get(2);
        var newRoundEnd = date(day(round.getEndDate()).plusDays(3));
        var req =
                new InnovationRoundCreationRequest(
                        null,
                        null,
                        newRoundEnd,
                        null,
                        null,
                        null,
                        null,
                        List.of(
                                request(
                                        sub,
                                        sub.getStartDate(),
                                        date(day(sub.getEndDate()).plusDays(2))),
                                request(
                                        scoring,
                                        date(day(scoring.getStartDate()).plusDays(2)),
                                        date(day(scoring.getEndDate()).plusDays(2))),
                                request(
                                        ann,
                                        date(day(ann.getStartDate()).plusDays(3)),
                                        newRoundEnd)));
        service.updateInnovationRound(round.getId(), req);
        assertEquals(day(newRoundEnd), day(round.getEndDate()));
        assertEquals(InnovationRoundStatus.ACTIVE, round.getInnovationRoundStatus());
        verify(phases).saveAll(any());
    }

    @Test
    void activeRoundCannotBeShortenedRestructuredOrHaveItsCriteriaChanged() {
        var round = active();
        var p = sorted(round);
        var sub = p.get(0);
        // shorter round
        assertThrows(
                AppException.class,
                () ->
                        service.updateInnovationRound(
                                round.getId(),
                                new InnovationRoundCreationRequest(
                                        null,
                                        null,
                                        date(day(round.getEndDate()).minusDays(1)),
                                        null,
                                        null,
                                        null,
                                        null,
                                        null)));
        // moving the start of a phase that already started
        var moved = new ArrayList<InnovationPhaseRequest>();
        p.forEach(x -> moved.add(request(x, x.getStartDate(), x.getEndDate())));
        moved.set(0, request(sub, date(day(sub.getStartDate()).plusDays(1)), sub.getEndDate()));
        assertThrows(
                AppException.class,
                () ->
                        service.updateInnovationRound(
                                round.getId(),
                                new InnovationRoundCreationRequest(
                                        null, null, null, null, null, null, null, moved)));
        // dropping a phase
        assertThrows(
                AppException.class,
                () ->
                        service.updateInnovationRound(
                                round.getId(),
                                new InnovationRoundCreationRequest(
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        moved.subList(0, 2))));
        // criteria
        assertThrows(
                AppException.class,
                () ->
                        service.updateInnovationRound(
                                round.getId(),
                                new InnovationRoundCreationRequest(
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        new InnovationDecisionRequest(
                                                null, null, null, null, null, null),
                                        null)));
        verify(rounds, never()).save(any());
    }

    @Test
    void announcementSettlesSchoolVotesWithoutAutoRecognitionAndPastRoundsComplete() {
        var councilService =
                org.mockito.Mockito.mock(fit.iuh.innovation.service.council.CouncilService.class);
        var lifecycle =
                new InnovationRoundLifecycleServiceImpl(
                        rounds,
                        innovations,
                        councilService,
                        org.mockito.Mockito.mock(
                                fit.iuh.innovation.repository.council.CouncilRepository.class),
                        org.mockito.Mockito.mock(
                                fit.iuh.notification.service.NotificationService.class));
        var announcing = InnovationRoundTestFixtures.accepting();
        announcing.setId("announcing");
        var start = InnovationSchedule.today().minusDays(12);
        announcing.setStartDate(date(start));
        announcing.setEndDate(date(InnovationSchedule.today().minusDays(1)));
        announcing.setInnovationPhases(
                Set.of(
                        InnovationRoundTestFixtures.phase(
                                PhaseTypeEnum.SUBMISSION, 1, start, start.plusDays(2), null),
                        InnovationRoundTestFixtures.phase(
                                PhaseTypeEnum.SCORING,
                                2,
                                start.plusDays(3),
                                start.plusDays(6),
                                ReviewCouncilLevelEnum.TRUONG),
                        InnovationRoundTestFixtures.phase(
                                PhaseTypeEnum.ANNOUNCEMENT,
                                3,
                                start.plusDays(7),
                                start.plusDays(11),
                                null)));
        var running = InnovationRoundTestFixtures.accepting(); // announcement still in the future
        running.setId("running");
        when(rounds.findAll()).thenReturn(List.of(announcing, running));

        lifecycle.runDaily();

        // công nhận chỉ qua quyết định công bố của QLKH: job không tự chuyển trạng thái sáng kiến
        verify(councilService).settleSchoolCouncils("announcing");
        verify(councilService, never()).settleSchoolCouncils("running");
        assertEquals(InnovationRoundStatus.COMPLETE, announcing.getInnovationRoundStatus());
        assertEquals(InnovationRoundStatus.ACTIVE, running.getInnovationRoundStatus());
    }

    @Test
    void roundTemplatesChangeOnlyWhileTheRoundIsDraft() { // đợt đang hoạt động giữ nguyên mẫu đã
        // kích hoạt
        assertDoesNotThrow(() -> TemplateRoundGuard.requireEditable(null));
        for (var status : InnovationRoundStatus.values()) {
            var round = InnovationRound.builder().innovationRoundStatus(status).build();
            if (status == InnovationRoundStatus.DRAFT)
                assertDoesNotThrow(() -> TemplateRoundGuard.requireEditable(round));
            else
                assertThrows(
                        MarkerTemplateValidationException.class,
                        () -> TemplateRoundGuard.requireEditable(round));
        }
    }
}
