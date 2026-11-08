package fit.iuh.innovation.service;

import fit.iuh.innovation.dto.request.innovation.InnovationPhaseRequest;
import fit.iuh.innovation.dto.request.innovation.InnovationRoundCreationRequest;
import fit.iuh.innovation.entity.Council;
import fit.iuh.innovation.entity.InnovationRound;
import fit.iuh.innovation.entity.enums.CouncilStatus;
import fit.iuh.innovation.entity.enums.InnovationRoundStatus;
import fit.iuh.innovation.entity.enums.PhaseTypeEnum;
import fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum;
import fit.iuh.innovation.repository.council.CouncilRepository;
import fit.iuh.innovation.repository.innovation.InnovationPhaseRepository;
import fit.iuh.innovation.repository.innovation.InnovationRoundRepository;
import fit.iuh.innovation.service.innovation.impl.InnovationRoundServiceImpl;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Rút ngắn giai đoạn chấm khiến hội đồng đang hoạt động "rơi" ra ngoài → từ chối, không ghi gì. */
@ExtendWith(MockitoExtension.class)
class InnovationRoundCouncilGuardTest {
    @Mock InnovationRoundRepository rounds;
    @Mock InnovationPhaseRepository phases;
    @Mock CouncilRepository councils;
    @InjectMocks InnovationRoundServiceImpl service;

    private Date d(String day) { return Date.from(Instant.parse(day + "T00:00:00Z")); }

    @Test
    void shrinkingScoringPhaseBelowActiveCouncilIsRejectedBeforeAnyWrite() {
        InnovationRound round = new InnovationRound();
        round.setId("round-1");
        round.setInnovationRoundStatus(InnovationRoundStatus.DRAFT);
        round.setStartDate(d("2026-11-01"));
        round.setEndDate(d("2026-11-30"));
        when(rounds.findById("round-1")).thenReturn(Optional.of(round));

        Council active = Council.builder().code("HD-KHOA-01").reviewCouncilLevelEnum(ReviewCouncilLevelEnum.KHOA)
                .status(CouncilStatus.IN_PROGRESS).startDate(d("2026-11-12")).endDate(d("2026-11-20")).build();
        when(councils.findByInnovationRound_IdAndStatusIn(eq("round-1"), anyCollection())).thenReturn(List.of(active));

        // Giai đoạn chấm Khoa mới chỉ tới 18/11, trong khi hội đồng làm việc tới 20/11
        List<InnovationPhaseRequest> newPhases = List.of(
                new InnovationPhaseRequest("Nộp", PhaseTypeEnum.SUBMISSION, d("2026-11-01"), d("2026-11-09"), null, null, 1, false, false),
                new InnovationPhaseRequest("Chấm Khoa", PhaseTypeEnum.SCORING, d("2026-11-10"), d("2026-11-18"), null, ReviewCouncilLevelEnum.KHOA, 2, false, false),
                new InnovationPhaseRequest("Công bố", PhaseTypeEnum.ANNOUNCEMENT, d("2026-11-25"), d("2026-11-30"), null, null, 3, false, false));
        var request = new InnovationRoundCreationRequest(null, null, null, null, null, null, null, newPhases);

        AppException ex = assertThrows(AppException.class, () -> service.updateInnovationRound("round-1", request));

        assertEquals(ErrorCode.ROUND_PHASE_CONFLICTS_WITH_COUNCIL, ex.getErrorCode());
        verify(phases, never()).deleteByInnovationRound_Id(any());
        verify(rounds, never()).save(any());
    }
}
