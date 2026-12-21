package fit.iuh.innovation.controller.demo;

import fit.iuh.innovation.dto.request.innovation.SchoolDecisionRequest;
import fit.iuh.innovation.entity.InnovationRound;
import fit.iuh.innovation.entity.enums.*;
import fit.iuh.innovation.repository.council.CouncilInnovationRepository;
import fit.iuh.innovation.repository.council.CouncilRepository;
import fit.iuh.innovation.repository.innovation.InnovationRoundRepository;
import fit.iuh.innovation.service.council.SchoolVotingService;
import fit.iuh.innovation.service.innovation.support.InnovationSchedule;
import fit.iuh.shared.dto.response.ApiResponse;
import fit.iuh.shared.exception.*;
import java.time.ZoneOffset;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

/** Đẩy bộ dữ liệu luyện tập (tách riêng) tới trước theo thời gian; lịch chạy thật không đổi. */
@RestController
@Profile("demo")
@RequestMapping("/api/demo/workflow")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class DemoWorkflowController {
    private static final String ROUND = "1c57a821-5d17-5180-8520-5a6b8f57200f";
    private static final String SCHOOL = "8aa65cf9-b049-5d5f-91c7-3063d55ffc88";
    private final InnovationRoundRepository rounds;
    private final CouncilRepository councils;
    private final CouncilInnovationRepository assignments;
    private final SchoolVotingService voting;
    private final JdbcTemplate jdbc;
    private final Environment environment;

    public record State(
            String roundId, String schoolCouncilId, boolean schoolReady, boolean canAdvance) {}

    private void requireDemo() {
        if (!"kltn_dashboard_demo"
                        .equals(jdbc.queryForObject("select current_database()", String.class))
                || !"kltn-dashboard-demo".equals(environment.getProperty("minio.bucket-name")))
            throw new AppException(ErrorCode.UNAUTHORIZED);
    }

    private State state(InnovationRound round) {
        var faculty =
                councils.findByInnovationRound_Id(ROUND).stream()
                        .filter(c -> c.getReviewCouncilLevelEnum() == ReviewCouncilLevelEnum.KHOA)
                        .toList();
        boolean ready =
                InnovationSchedule.canScore(
                        round, ReviewCouncilLevelEnum.TRUONG, InnovationSchedule.today());
        return new State(
                ROUND,
                SCHOOL,
                ready,
                !ready
                        && faculty.size() == 3
                        && faculty.stream()
                                .allMatch(c -> c.getStatus() == CouncilStatus.COMPLETED));
    }

    @GetMapping
    @Transactional(readOnly = true)
    public ApiResponse<State> get() {
        requireDemo();
        return ApiResponse.<State>builder()
                .result(state(rounds.findById(ROUND).orElseThrow()))
                .build();
    }

    @PostMapping("/school")
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(
            value = {"councils", "innovations", "innovation"},
            allEntries = true)
    public ApiResponse<State> advance() {
        requireDemo();
        var round = rounds.findForCouncilCreation(ROUND).orElseThrow();
        if (state(round).schoolReady())
            return ApiResponse.<State>builder().result(state(round)).build();
        if (!state(round).canAdvance())
            throw new AppException(
                    ErrorCode.INVALID_INNOVATION_STATUS,
                    "Chấm đủ và đóng cả 3 hội đồng Khoa trước khi chuẩn bị vòng Trường.");
        var today = InnovationSchedule.today();
        round.setStartDate(date(today.minusDays(12)));
        round.setEndDate(date(today.plusDays(19)));
        for (var phase : round.getInnovationPhases()) {
            int begin =
                    phase.getPhaseType() == PhaseTypeEnum.SUBMISSION
                            ? -12
                            : phase.getPhaseType() == PhaseTypeEnum.ANNOUNCEMENT
                                    ? 15
                                    : phase.getReviewCouncilLevel() == ReviewCouncilLevelEnum.KHOA
                                            ? -2
                                            : 0;
            int end =
                    phase.getPhaseType() == PhaseTypeEnum.SUBMISSION
                            ? -3
                            : phase.getPhaseType() == PhaseTypeEnum.ANNOUNCEMENT
                                    ? 19
                                    : phase.getReviewCouncilLevel() == ReviewCouncilLevelEnum.KHOA
                                            ? -1
                                            : 14;
            phase.setStartDate(date(today.plusDays(begin)));
            phase.setEndDate(date(today.plusDays(end)));
        }
        var school = councils.lockById(SCHOOL).orElseThrow();
        school.setStartDate(date(today));
        school.setEndDate(date(today.plusDays(14)));
        var actor = SecurityContextHolder.getContext().getAuthentication();
        try {
            for (var item : assignments.findByCouncil_Id(SCHOOL)) {
                if (item.getInnovation().getStatus() != InnovationStatus.PENDING_TRUONG_REVIEW)
                    continue;
                for (String login : List.of("demo.school-0", "demo.school-1")) {
                    SecurityContextHolder.getContext()
                            .setAuthentication(
                                    UsernamePasswordAuthenticationToken.authenticated(
                                            login, null, List.of()));
                    if (voting.summary(SCHOOL, item.getInnovation().getId()).canVote())
                        voting.vote(
                                SCHOOL,
                                item.getInnovation().getId(),
                                new SchoolDecisionRequest(
                                        true,
                                        "Phiếu mẫu phục vụ thực hành demo; chờ demo.admin biểu quyết."));
                }
            }
        } finally {
            SecurityContextHolder.getContext().setAuthentication(actor);
        }
        return ApiResponse.<State>builder().result(state(round)).build();
    }

    private static Date date(java.time.LocalDate day) {
        return Date.from(day.atStartOfDay(ZoneOffset.UTC).toInstant());
    }
}
