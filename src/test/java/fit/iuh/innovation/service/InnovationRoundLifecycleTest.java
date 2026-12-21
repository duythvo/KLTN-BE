package fit.iuh.innovation.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import fit.iuh.innovation.dto.request.innovation.*;
import fit.iuh.innovation.entity.*;
import fit.iuh.innovation.entity.enums.InnovationRoundStatus;
import fit.iuh.innovation.mapper.*;
import fit.iuh.innovation.repository.innovation.*;
import fit.iuh.innovation.service.innovation.impl.InnovationRoundServiceImpl;
import fit.iuh.shared.exception.AppException;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class InnovationRoundLifecycleTest {
    @Mock fit.iuh.innovation.service.innovation.ScoringRuleSetService ruleSets;
    @Mock InnovationDecisionRepository decisions;
    @Mock InnovationRoundRepository rounds;
    @Mock InnovationPhaseRepository phases;
    @Mock InnovationRoundMapper mapper;
    @Mock InnovationPhaseMapper phaseMapper;
    @Mock fit.iuh.innovation.service.form.FormTemplateService formTemplates;
    @InjectMocks InnovationRoundServiceImpl service;

    List<InnovationPhaseRequest> requests(InnovationRound round) {
        return round.getInnovationPhases().stream()
                .sorted(Comparator.comparing(InnovationPhase::getPhaseOrder))
                .map(
                        p ->
                                new InnovationPhaseRequest(
                                        p.getName(),
                                        p.getPhaseType(),
                                        p.getStartDate(),
                                        p.getEndDate(),
                                        p.getDescription(),
                                        p.getReviewCouncilLevel(),
                                        p.getPhaseOrder(),
                                        p.isDeadline(),
                                        p.isAllowLateSubmission()))
                .toList();
    }

    @ParameterizedTest
    @EnumSource(InnovationRoundStatus.class)
    void creationAlwaysProducesDraftEvenIfClientRequestsAnotherStatus(
            InnovationRoundStatus status) {
        var round = InnovationRoundTestFixtures.accepting();
        var request =
                new InnovationRoundCreationRequest(
                        "Round",
                        round.getStartDate(),
                        round.getEndDate(),
                        "",
                        "2026-2027",
                        status,
                        null,
                        requests(round));
        when(ruleSets.forRound(null)).thenReturn(InnovationRoundTestFixtures.scoringDecision());
        when(mapper.toInnovationRound(request)).thenReturn(round);
        when(phaseMapper.toInnovationPhase(request.innovationPhaseRequests()))
                .thenReturn(new ArrayList<>(round.getInnovationPhases()));
        when(rounds.save(round)).thenReturn(round);
        service.createInnovationRound(request);
        assertEquals(InnovationRoundStatus.DRAFT, round.getInnovationRoundStatus());
    }

    @Test
    void validDraftActivatesAndOrdinaryEditingCannotChangeStatus() {
        var round = InnovationRoundTestFixtures.accepting();
        round.setInnovationRoundStatus(InnovationRoundStatus.DRAFT);
        when(rounds.findById(round.getId())).thenReturn(Optional.of(round));
        when(phases.findByInnovationRound_Id(round.getId()))
                .thenReturn(new ArrayList<>(round.getInnovationPhases()));
        when(rounds.save(round)).thenReturn(round);
        service.updateInnovationRound(
                round.getId(),
                new InnovationRoundCreationRequest(
                        "Renamed", null, null, null, null, null, null, null));
        assertEquals(InnovationRoundStatus.DRAFT, round.getInnovationRoundStatus());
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
                                        InnovationRoundStatus.ACTIVE,
                                        null,
                                        null)));
        service.activateInnovationRound(round.getId());
        assertEquals(InnovationRoundStatus.ACTIVE, round.getInnovationRoundStatus());
        assertThrows(AppException.class, () -> service.activateInnovationRound(round.getId()));
    }

    @Test
    void invalidScheduleCannotActivateOrWriteTheRound() {
        var round = InnovationRoundTestFixtures.accepting();
        round.setInnovationRoundStatus(InnovationRoundStatus.DRAFT);
        when(rounds.findById(round.getId())).thenReturn(Optional.of(round));
        when(phases.findByInnovationRound_Id(round.getId())).thenReturn(List.of());
        assertThrows(AppException.class, () -> service.activateInnovationRound(round.getId()));
        assertEquals(InnovationRoundStatus.DRAFT, round.getInnovationRoundStatus());
        verify(rounds, never()).save(any());
    }
}
