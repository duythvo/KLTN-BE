package fit.iuh.innovation.service;

import static org.junit.jupiter.api.Assertions.*;

import fit.iuh.innovation.dto.request.council.CouncilScoreRequest;
import fit.iuh.innovation.dto.request.innovation.InnovationCreateRequest;
import fit.iuh.innovation.dto.request.innovation.InnovationPhaseRequest;
import fit.iuh.innovation.dto.request.innovation.InnovationRoundCreationRequest;
import fit.iuh.innovation.entity.*;
import fit.iuh.innovation.entity.enums.*;
import fit.iuh.innovation.repository.council.*;
import fit.iuh.innovation.repository.innovation.*;
import fit.iuh.innovation.service.council.CouncilService;
import fit.iuh.innovation.service.innovation.InnovationRoundService;
import fit.iuh.innovation.service.innovation.InnovationService;
import fit.iuh.innovation.service.innovation.support.InnovationSchedule;
import fit.iuh.shared.entity.*;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.repository.user.UserRepository;
import fit.iuh.shared.runner.AdminUserInitializer;
import fit.iuh.shared.runner.DatabaseConstraintMigrator;
import jakarta.persistence.EntityManager;
import java.time.ZoneOffset;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

/** Opt in with -Dkltn.database.tests=true. All fixture writes are rolled back. */
@SpringBootTest(
        properties = {
            "spring.jpa.hibernate.ddl-auto=none",
            "spring.jpa.show-sql=false",
            "migration.minio.enabled=false"
        })
@Transactional
@EnabledIfSystemProperty(named = "kltn.database.tests", matches = "true")
class InnovationPhaseDatabaseIT {
    @MockitoBean AdminUserInitializer initializer;
    @MockitoBean DatabaseConstraintMigrator constraintMigrator;
    @Autowired InnovationRoundService roundService;
    @Autowired fit.iuh.innovation.controller.innovation.InnovationRoundController roundController;
    @Autowired InnovationService innovationService;
    @Autowired CouncilService councilService;
    @Autowired InnovationRoundRepository rounds;
    @Autowired InnovationRepository innovations;
    @Autowired CouncilRepository councils;
    @Autowired CouncilMemberRepository members;
    @Autowired CouncilInnovationRepository assignments;
    @Autowired ReviewScoreRepository scores;
    @Autowired UserRepository users;
    @Autowired EntityManager em;
    @Autowired org.springframework.cache.CacheManager cacheManager;
    final java.util.List<String> cachedIds = new java.util.ArrayList<>();
    User actor;

    @BeforeEach
    void login() {
        String login = "phase-it-" + UUID.randomUUID();
        actor =
                users.save(
                        User.builder()
                                .personalId(login)
                                .fullName("Phase integration fixture")
                                .email(login + "@example.invalid")
                                .roles(Set.of())
                                .build());
        SecurityContextHolder.getContext()
                .setAuthentication(new TestingAuthenticationToken(login, "test"));
    }

    @AfterEach
    void logout() {
        var cache = cacheManager.getCache("innovation");
        if (cache != null) cachedIds.forEach(cache::evict);
        SecurityContextHolder.clearContext();
    }

    Date date(int offset) {
        return Date.from(
                InnovationSchedule.today()
                        .plusDays(offset)
                        .atStartOfDay(ZoneOffset.UTC)
                        .toInstant());
    }

    InnovationRound round(int shift, boolean late) {
        var phases =
                List.of(
                        new InnovationPhaseRequest(
                                "Submission",
                                PhaseTypeEnum.SUBMISSION,
                                date(shift),
                                date(shift + 4),
                                "",
                                null,
                                1,
                                !late,
                                late),
                        new InnovationPhaseRequest(
                                "Scoring",
                                PhaseTypeEnum.SCORING,
                                date(shift + 5),
                                date(shift + 9),
                                "",
                                ReviewCouncilLevelEnum.KHOA,
                                2,
                                false,
                                false),
                        new InnovationPhaseRequest(
                                "Publication",
                                PhaseTypeEnum.ANNOUNCEMENT,
                                date(shift + 10),
                                date(shift + 14),
                                "",
                                null,
                                3,
                                false,
                                false));
        var saved =
                roundService.createInnovationRound(
                        new InnovationRoundCreationRequest(
                                "PHASE_IT_" + UUID.randomUUID(),
                                date(shift),
                                date(shift + 14),
                                "Rollback test fixture",
                                "2026-2027",
                                InnovationRoundStatus.DRAFT,
                                null,
                                phases));
        roundService.activateInnovationRound(saved.innovationRound().id());
        em.flush();
        return rounds.findById(saved.innovationRound().id()).orElseThrow();
    }

    InnovationCreateRequest request(InnovationRound round, String action) {
        return new InnovationCreateRequest(
                "PHASE_IT_Innovation",
                "",
                action,
                true,
                null,
                List.of(),
                List.of(),
                List.of(),
                round.getId());
    }

    record ScoringFixture(Council council, Innovation innovation, CouncilMember member) {}

    ScoringFixture scoringFixture(InnovationRound round) {
        var council =
                councils.save(
                        Council.builder()
                                .code("PHASE_IT_" + UUID.randomUUID())
                                .name("Phase integration council")
                                .status(CouncilStatus.IN_PROGRESS)
                                .reviewCouncilLevelEnum(ReviewCouncilLevelEnum.KHOA)
                                .innovationRound(round)
                                .build());
        var member =
                members.save(
                        CouncilMember.builder()
                                .council(council)
                                .user(actor)
                                .role(CouncilRole.UY_VIEN)
                                .build());
        var innovation =
                innovations.save(
                        Innovation.builder()
                                .innovationName("PHASE_IT_Assigned")
                                .status(InnovationStatus.PENDING_KHOA_REVIEW)
                                .innovationRound(round)
                                .user(actor)
                                .createdBy(actor.getPersonalId())
                                .build());
        assignments.save(
                CouncilInnovation.builder().council(council).innovation(innovation).build());
        em.flush();
        return new ScoringFixture(council, innovation, member);
    }

    @Test
    void submissionPersistsInSelectedRoundDuringSubmissionPhase() {
        var selected = round(-2, false);
        round(-7, false); // Another open round is scoring; it must not replace the selected round.
        var response = innovationService.createInnovation(request(selected, "SUBMIT"));
        em.flush();
        var saved = innovations.findById(response.id()).orElseThrow();
        assertEquals(InnovationStatus.SUBMITTED, saved.getStatus());
        assertEquals(selected.getId(), saved.getInnovationRound().getId());
        assertTrue(roundService.getOperationWindow(selected.getId()).submissionAllowed());
    }

    @ParameterizedTest
    @ValueSource(ints = {-7, -12})
    void everySubmissionRouteRejectsScoringAndPublicationEvenWithLateFlag(int shift) {
        var round = round(shift, true);
        var draft =
                innovations.save(
                        Innovation.builder()
                                .innovationName("PHASE_IT_ExpiredDraft")
                                .status(InnovationStatus.DRAFT)
                                .innovationRound(round)
                                .createdBy(actor.getPersonalId())
                                .user(actor)
                                .build());
        assertFalse(roundService.getOperationWindow(round.getId()).submissionAllowed());
        assertEquals(
                ErrorCode.SUBMISSION_WINDOW_CLOSED,
                assertThrows(
                                AppException.class,
                                () -> innovationService.createInnovation(request(round, "DRAFT")))
                        .getErrorCode());
        assertEquals(
                ErrorCode.SUBMISSION_WINDOW_CLOSED,
                assertThrows(
                                AppException.class,
                                () -> innovationService.createInnovation(request(round, "SUBMIT")))
                        .getErrorCode());
        assertEquals(
                ErrorCode.SUBMISSION_WINDOW_CLOSED,
                assertThrows(
                                AppException.class,
                                () ->
                                        innovationService.updateInnovation(
                                                draft.getId(), request(round, "SUBMIT")))
                        .getErrorCode());
        assertEquals(
                ErrorCode.SUBMISSION_WINDOW_CLOSED,
                assertThrows(
                                AppException.class,
                                () ->
                                        innovationService.updateInnovation(
                                                draft.getId(), request(round, "DRAFT")))
                        .getErrorCode());
        assertEquals(
                ErrorCode.SUBMISSION_WINDOW_CLOSED,
                assertThrows(
                                AppException.class,
                                () -> innovationService.submitInnovation(draft.getId()))
                        .getErrorCode());
        em.flush();
        assertEquals(
                InnovationStatus.DRAFT,
                innovations.findById(draft.getId()).orElseThrow().getStatus());
    }

    @Test
    void scoreCreateUpdateDeletePersistOnlyInScoringPhase() {
        var fixture = scoringFixture(round(-7, false));
        var score =
                councilService.scoreInnovation(
                        fixture.council().getId(),
                        fixture.innovation().getId(),
                        new CouncilScoreRequest(80, null, null));
        em.flush();
        assertEquals(80, scores.findById(score.id()).orElseThrow().getActualScore());
        councilService.updateScore(
                fixture.council().getId(),
                fixture.innovation().getId(),
                score.id(),
                new CouncilScoreRequest(90, null, null));
        em.flush();
        assertEquals(90, scores.findById(score.id()).orElseThrow().getActualScore());
        councilService.deleteScore(
                fixture.council().getId(), fixture.innovation().getId(), score.id());
        em.flush();
        assertFalse(scores.existsById(score.id()));
    }

    @ParameterizedTest
    @ValueSource(ints = {-2, -12})
    void scoreMutationsRejectSubmissionAndPublicationAndPreserveExistingScore(int shift) {
        var fixture = scoringFixture(round(shift, false));
        assertEquals(
                ErrorCode.SCORING_WINDOW_CLOSED,
                assertThrows(
                                AppException.class,
                                () ->
                                        councilService.scoreInnovation(
                                                fixture.council().getId(),
                                                fixture.innovation().getId(),
                                                new CouncilScoreRequest(80, null, null)))
                        .getErrorCode());
        var score =
                scores.save(
                        ReviewScore.builder()
                                .councilMember(fixture.member())
                                .innovation(fixture.innovation())
                                .actualScore(75)
                                .build());
        em.flush();
        assertEquals(
                ErrorCode.SCORING_WINDOW_CLOSED,
                assertThrows(
                                AppException.class,
                                () ->
                                        councilService.updateScore(
                                                fixture.council().getId(),
                                                fixture.innovation().getId(),
                                                score.getId(),
                                                new CouncilScoreRequest(90, null, null)))
                        .getErrorCode());
        assertEquals(
                ErrorCode.SCORING_WINDOW_CLOSED,
                assertThrows(
                                AppException.class,
                                () ->
                                        councilService.deleteScore(
                                                fixture.council().getId(),
                                                fixture.innovation().getId(),
                                                score.getId()))
                        .getErrorCode());
        em.flush();
        assertEquals(75, scores.findById(score.getId()).orElseThrow().getActualScore());
    }

    @Test
    @EnabledIfSystemProperty(named = "kltn.seeded.round.tests", matches = "true")
    void retainedDemoRoundsHaveValidSchedulesAndDistinctOperationWindows() {
        var retained = rounds.findAll();
        assertEquals(2, retained.size());
        int accepting = 0;
        int scoring = 0;
        for (var round : retained) {
            var phases =
                    round.getInnovationPhases().stream()
                            .sorted(java.util.Comparator.comparing(InnovationPhase::getPhaseOrder))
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
            assertEquals(4, phases.size());
            InnovationSchedule.validate(round.getStartDate(), round.getEndDate(), phases);
            var window = roundService.getOperationWindow(round.getId());
            assertFalse(window.submissionAllowed() && window.khoaScoringAllowed());
            assertFalse(window.truongScoringAllowed());
            accepting += window.submissionAllowed() ? 1 : 0;
            scoring += window.khoaScoringAllowed() ? 1 : 0;
        }
        assertEquals(1, accepting);
        assertEquals(1, scoring);
    }

    @ParameterizedTest
    @EnumSource(PhaseTypeEnum.class)
    void creatingOrUpdatingRoundCannotOmitAnyRequiredPhase(PhaseTypeEnum missing) {
        var existing = round(-2, false);
        existing.setInnovationRoundStatus(InnovationRoundStatus.DRAFT);
        em.flush();
        var filtered = new java.util.ArrayList<InnovationPhaseRequest>();
        existing.getInnovationPhases().stream()
                .sorted(java.util.Comparator.comparing(InnovationPhase::getPhaseOrder))
                .filter(p -> p.getPhaseType() != missing)
                .forEach(
                        p ->
                                filtered.add(
                                        new InnovationPhaseRequest(
                                                p.getName(),
                                                p.getPhaseType(),
                                                p.getStartDate(),
                                                p.getEndDate(),
                                                p.getDescription(),
                                                p.getReviewCouncilLevel(),
                                                filtered.size() + 1,
                                                false,
                                                false)));
        for (var status : List.of(InnovationRoundStatus.DRAFT, InnovationRoundStatus.ACTIVE)) {
            var incomplete =
                    new InnovationRoundCreationRequest(
                            "PHASE_IT_Incomplete",
                            existing.getStartDate(),
                            existing.getEndDate(),
                            "",
                            "2026-2027",
                            status,
                            null,
                            filtered);
            assertEquals(
                    ErrorCode.ROUND_PHASES_REQUIRED,
                    assertThrows(
                                    AppException.class,
                                    () -> roundService.createInnovationRound(incomplete))
                            .getErrorCode());
            assertEquals(
                    status == InnovationRoundStatus.DRAFT
                            ? ErrorCode.ROUND_PHASES_REQUIRED
                            : ErrorCode.INNOVATION_ROUND_CANNOT_BE_EDITED,
                    assertThrows(
                                    AppException.class,
                                    () ->
                                            roundService.updateInnovationRound(
                                                    existing.getId(), incomplete))
                            .getErrorCode());
        }
        em.flush();
        assertEquals(
                3, rounds.findById(existing.getId()).orElseThrow().getInnovationPhases().size());
        assertEquals(InnovationRoundStatus.DRAFT, existing.getInnovationRoundStatus());
    }

    @Test
    void explicitRoundBindingDraftSaveAndSubmissionStayInTheSameRound() {
        var selected = round(-2, false);
        var other = round(-2, false);
        var created = innovationService.createInnovation(request(selected, "DRAFT"));
        cachedIds.add(created.id());
        var saved = innovations.findById(created.id()).orElseThrow();
        assertEquals(selected.getId(), saved.getInnovationRound().getId());
        assertEquals(
                ErrorCode.INVALID_INNOVATION_ROUND,
                assertThrows(
                                AppException.class,
                                () ->
                                        innovationService.updateInnovation(
                                                created.id(), request(other, "DRAFT")))
                        .getErrorCode());
        innovationService.updateInnovation(created.id(), request(selected, "DRAFT"));
        innovationService.submitInnovation(created.id());
        em.flush();
        assertEquals(InnovationStatus.SUBMITTED, saved.getStatus());
        assertEquals(selected.getId(), saved.getInnovationRound().getId());
    }

    @Test
    void orphanDraftMustChooseRoundBeforeItCanBeSavedOrSubmitted() {
        var selected = round(-2, false);
        var orphan =
                innovations.save(
                        Innovation.builder()
                                .innovationName("PHASE_IT_Orphan")
                                .status(InnovationStatus.DRAFT)
                                .createdBy(actor.getPersonalId())
                                .user(actor)
                                .build());
        cachedIds.add(orphan.getId());
        assertEquals(
                ErrorCode.INNOVATION_ROUND_REQUIRED,
                assertThrows(
                                AppException.class,
                                () -> innovationService.submitInnovation(orphan.getId()))
                        .getErrorCode());
        innovationService.updateInnovation(orphan.getId(), request(selected, "DRAFT"));
        em.flush();
        assertEquals(selected.getId(), orphan.getInnovationRound().getId());
    }

    InnovationRoundCreationRequest copySchedule(InnovationRound round) {
        var phases =
                round.getInnovationPhases().stream()
                        .sorted(java.util.Comparator.comparing(InnovationPhase::getPhaseOrder))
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
        return new InnovationRoundCreationRequest(
                "PHASE_IT_AuthorizedRound",
                round.getStartDate(),
                round.getEndDate(),
                "",
                "2026-2027",
                InnovationRoundStatus.DRAFT,
                null,
                phases);
    }

    @Test
    void teacherCannotCreateAnOpenRoundToBypassSubmissionRestrictions() {
        var request = copySchedule(round(-2, false));
        long before = rounds.count();
        SecurityContextHolder.getContext()
                .setAuthentication(
                        new TestingAuthenticationToken(
                                actor.getPersonalId(), "test", "ROLE_GIANG_VIEN"));
        assertThrows(
                org.springframework.security.access.AccessDeniedException.class,
                () -> roundController.createInnovationRound(request));
        assertEquals(before, rounds.count());
    }

    @Test
    void roundAdministratorCanCreateACompleteRound() {
        var request = copySchedule(round(-2, false));
        SecurityContextHolder.getContext()
                .setAuthentication(
                        new TestingAuthenticationToken(
                                actor.getPersonalId(), "test", "ROLE_QUAN_TRI_VIEN_QLKH_HTQT"));
        var response = roundController.createInnovationRound(request);
        assertNotNull(response.getResult().innovationRound().id());
        assertEquals(3, response.getResult().innovationPhases().size());
    }
}
