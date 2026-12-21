package fit.iuh.innovation.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import fit.iuh.innovation.dto.request.innovation.InnovationPhaseRequest;
import fit.iuh.innovation.dto.request.innovation.InnovationRoundCreationRequest;
import fit.iuh.innovation.entity.InnovationPhase;
import fit.iuh.innovation.entity.InnovationRound;
import fit.iuh.innovation.entity.enums.InnovationRoundStatus;
import fit.iuh.innovation.entity.enums.PhaseTypeEnum;
import fit.iuh.innovation.repository.innovation.InnovationPhaseRepository;
import fit.iuh.innovation.repository.innovation.InnovationRoundRepository;
import fit.iuh.innovation.service.innovation.impl.InnovationRoundServiceImpl;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class InnovationRoundScheduleValidationTest {
    @Mock InnovationRoundRepository rounds;
    @Mock InnovationPhaseRepository phases;
    @InjectMocks InnovationRoundServiceImpl service;

    private Date date(String day) {
        return Date.from(Instant.parse(day + "T00:00:00Z"));
    }

    private InnovationRoundCreationRequest request(
            Date start, Date end, List<InnovationPhaseRequest> requests) {
        return new InnovationRoundCreationRequest(
                "Đợt 1", start, end, "", "2026-2027", InnovationRoundStatus.DRAFT, null, requests);
    }

    @Test
    void createRejectsInvalidScheduleBeforeWriting() {
        var request = request(date("2026-11-01"), date("2026-11-30"), List.of());
        assertEquals(
                ErrorCode.ROUND_PHASES_REQUIRED,
                assertThrows(AppException.class, () -> service.createInnovationRound(request))
                        .getErrorCode());
        verifyNoInteractions(rounds, phases);
    }

    @Test
    void updatingRoundBoundsChecksRetainedPhasesBeforeDeletingOrSaving() {
        var round = new InnovationRound();
        round.setId("round-1");
        round.setInnovationRoundStatus(InnovationRoundStatus.DRAFT);
        round.setStartDate(date("2026-11-01"));
        round.setEndDate(date("2026-11-30"));
        var phase = new InnovationPhase();
        phase.setName("Nộp hồ sơ");
        phase.setPhaseType(PhaseTypeEnum.SUBMISSION);
        phase.setPhaseOrder(1);
        phase.setStartDate(date("2026-11-01"));
        phase.setEndDate(date("2026-11-20"));
        when(rounds.findById("round-1")).thenReturn(Optional.of(round));
        when(phases.findByInnovationRound_Id("round-1")).thenReturn(List.of(phase));

        assertEquals(
                ErrorCode.PHASE_DATES_INVALID,
                assertThrows(
                                AppException.class,
                                () ->
                                        service.updateInnovationRound(
                                                "round-1", request(null, date("2026-11-10"), null)))
                        .getErrorCode());
        assertEquals(date("2026-11-30"), round.getEndDate());
        verify(rounds, never()).save(any());
        verify(phases, never()).deleteByInnovationRound_Id(any());
        verify(phases, never()).saveAll(any());
    }
}
