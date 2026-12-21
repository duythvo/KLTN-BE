package fit.iuh.innovation.service;

import static org.junit.jupiter.api.Assertions.*;

import fit.iuh.innovation.dto.request.council.*;
import fit.iuh.innovation.dto.request.innovation.SchoolDecisionRequest;
import fit.iuh.innovation.entity.*;
import fit.iuh.innovation.entity.enums.*;
import fit.iuh.innovation.mapper.*;
import fit.iuh.innovation.repository.council.*;
import fit.iuh.innovation.repository.innovation.*;
import fit.iuh.innovation.service.council.impl.CouncilServiceImpl;
import fit.iuh.innovation.service.innovation.SchoolInnovationDecisionService;
import fit.iuh.innovation.service.innovation.impl.SchoolInnovationDecisionServiceImpl;
import fit.iuh.shared.constant.PredefinedRole;
import fit.iuh.shared.entity.*;
import fit.iuh.shared.entity.Role;
import fit.iuh.shared.repository.user.UserRepository;
import jakarta.persistence.EntityManager;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.context.annotation.*;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.*;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

@DataJpaTest(
        showSql = false,
        properties = {
            "spring.datasource.url=jdbc:h2:mem:council-workflow;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE,USER,YEAR;LOCK_TIMEOUT=10000",
            "spring.datasource.driver-class-name=org.h2.Driver",
            "spring.datasource.username=sa",
            "spring.datasource.password=",
            "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
            "spring.jpa.hibernate.ddl-auto=create-drop",
            "spring.jpa.show-sql=false"
        })
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ContextConfiguration(classes = CouncilWorkflowPersistenceTest.Config.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class CouncilWorkflowPersistenceTest {
    @Configuration
    @EnableMethodSecurity
    @EntityScan(basePackageClasses = {Innovation.class, User.class})
    @EnableJpaRepositories(
            basePackageClasses = {
                UserRepository.class,
                fit.iuh.shared.repository.department.DepartmentRepository.class,
                fit.iuh.innovation.repository.AdminAuditRepository.class
            })
    @Import({
        CouncilServiceImpl.class,
        SchoolInnovationDecisionServiceImpl.class,
        fit.iuh.innovation.service.council.impl.SchoolVotingServiceImpl.class,
        fit.iuh.innovation.service.council.impl.CouncilDistributionServiceImpl.class
    })
    static class Config {
        @Bean
        CouncilMapper councilMapper() {
            return new CouncilMapperImpl();
        }

        @Bean
        InnovationMapper innovationMapper() {
            return new InnovationMapperImpl();
        }

        @Bean
        ObjectMapper json() {
            return new ObjectMapper();
        }

        @Bean
        fit.iuh.notification.service.NotificationService notifications() {
            return org.mockito.Mockito.mock(fit.iuh.notification.service.NotificationService.class);
        }
    }

    @Autowired EntityManager em;
    @Autowired PlatformTransactionManager transactions;
    @Autowired CouncilServiceImpl councils;
    @Autowired SchoolInnovationDecisionService school;
    @Autowired InnovationRepository ideas;
    @Autowired CouncilInnovationRepository assignments;
    @Autowired CouncilRepository councilRepository;

    record Fixture(
            String login,
            String roundId,
            String departmentId,
            List<CouncilMemberCreateRequest> members,
            String scoredId,
            String trackedId,
            List<CouncilMemberCreateRequest> otherMembers) {}

    Fixture fixture() {
        return new TransactionTemplate(transactions)
                .execute(
                        tx -> {
                            String suffix = UUID.randomUUID().toString();
                            var department =
                                    Department.builder()
                                            .departmentName("Department " + suffix)
                                            .departmentCode(suffix)
                                            .build();
                            em.persist(department);
                            // thành viên hội đồng là tài khoản thường (quản trị hệ thống không
                            // được chọn vào hội đồng); quyền thao tác lấy từ token ROLE_ADMIN
                            Role role = em.find(Role.class, PredefinedRole.GIANG_VIEN);
                            if (role == null) {
                                role = Role.builder().name(PredefinedRole.GIANG_VIEN).build();
                                em.persist(role);
                            }
                            var users = new ArrayList<User>();
                            for (int n = 0;
                                    n < 7;
                                    n++) { // 0–2: hội đồng thứ nhất, 3: tác giả, 4–6: hội đồng thứ
                                // hai (mỗi người một hội đồng mỗi cấp)
                                var user =
                                        User.builder()
                                                .personalId(suffix + n)
                                                .fullName("Fixture " + n)
                                                .department(department)
                                                .roles(Set.of(role))
                                                .build();
                                em.persist(user);
                                users.add(user);
                            }
                            var round =
                                    InnovationRoundTestFixtures.scoring(
                                            ReviewCouncilLevelEnum.KHOA);
                            round.setId(null);
                            round.setInnovationDecision(null);
                            round.getInnovationPhases()
                                    .forEach(phase -> phase.setInnovationRound(round));
                            em.persist(round);
                            List<Innovation> all = new ArrayList<>();
                            for (int n = 0; n < 14; n++) {
                                var idea =
                                        Innovation.builder()
                                                .innovationName("Workflow " + suffix + n)
                                                .user(users.get(3))
                                                .innovationRound(round)
                                                .status(
                                                        n == 13
                                                                ? InnovationStatus.DRAFT
                                                                : InnovationStatus.SUBMITTED)
                                                .isScore(n < 12)
                                                .build();
                                em.persist(idea);
                                all.add(idea);
                            }
                            em.flush();
                            return new Fixture(
                                    users.getFirst().getPersonalId(),
                                    round.getId(),
                                    department.getId(),
                                    List.of(
                                            new CouncilMemberCreateRequest(
                                                    users.get(0).getId(), CouncilRole.CHU_TICH),
                                            new CouncilMemberCreateRequest(
                                                    users.get(1).getId(), CouncilRole.THU_KY),
                                            new CouncilMemberCreateRequest(
                                                    users.get(2).getId(), CouncilRole.UY_VIEN)),
                                    all.get(0).getId(),
                                    all.get(12).getId(),
                                    List.of(
                                            new CouncilMemberCreateRequest(
                                                    users.get(4).getId(), CouncilRole.CHU_TICH),
                                            new CouncilMemberCreateRequest(
                                                    users.get(5).getId(), CouncilRole.THU_KY),
                                            new CouncilMemberCreateRequest(
                                                    users.get(6).getId(), CouncilRole.UY_VIEN)));
                        });
    }

    void login(Fixture f) {
        SecurityContextHolder.getContext()
                .setAuthentication(new TestingAuthenticationToken(f.login(), "test", "ROLE_ADMIN"));
    }

    CouncilCreateRequest request(Fixture f) {
        return request(f, f.members());
    }

    CouncilCreateRequest request(Fixture f, List<CouncilMemberCreateRequest> members) {
        return new CouncilCreateRequest(
                null,
                "Workflow council",
                null,
                ReviewCouncilLevelEnum.KHOA,
                f.departmentId(),
                f.roundId(),
                members);
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void assignsAllPagesAndPreservesTrackingStatusWithoutBackfill() {
        var f = fixture();
        login(f);
        var created = councils.createDepartmentCouncil(request(f));
        var detail = councils.getCouncil(created.id());
        assertEquals(13, detail.assignedInnovationsCount());
        assertEquals(12, detail.progress().pending());
        assertEquals(1, detail.progress().trackingOnly());
        assertEquals(
                10,
                councils.getCouncilInnovations(created.id(), PageRequest.of(0, 10), null, null)
                        .getContent()
                        .size());
        assertEquals(
                3,
                councils.getCouncilInnovations(created.id(), PageRequest.of(1, 10), null, null)
                        .getContent()
                        .size());
        new TransactionTemplate(transactions)
                .executeWithoutResult(
                        tx -> {
                            assertEquals(
                                    InnovationStatus.SUBMITTED,
                                    ideas.findById(f.trackedId()).orElseThrow().getStatus());
                            assertEquals(
                                    InnovationStatus.PENDING_KHOA_REVIEW,
                                    ideas.findById(f.scoredId()).orElseThrow().getStatus());
                        });
        assertEquals(13, councils.getCouncil(created.id()).assignedInnovationsCount());
    }

    /**
     * Nhiều hội đồng Khoa trong một đợt (2026-12-08): tạo đồng thời vẫn không gán một sáng kiến vào
     * hai hội đồng.
     */
    @Test
    void concurrentCreationNeverAssignsAnIdeaTwice() throws Exception {
        var f = fixture();
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            java.util.function.Function<List<CouncilMemberCreateRequest>, Callable<Boolean>>
                    create =
                            members ->
                                    () -> {
                                        login(f);
                                        ready.countDown();
                                        start.await();
                                        try {
                                            councils.createDepartmentCouncil(request(f, members));
                                            return true;
                                        } finally {
                                            SecurityContextHolder.clearContext();
                                        }
                                    };
            var a = pool.submit(create.apply(f.members()));
            var b = pool.submit(create.apply(f.otherMembers()));
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            assertTrue(a.get(20, TimeUnit.SECONDS));
            assertTrue(b.get(20, TimeUnit.SECONDS));
        }
        assertEquals(2, councilRepository.findByInnovationRound_Id(f.roundId()).size());
        new TransactionTemplate(transactions)
                .executeWithoutResult(
                        tx -> {
                            for (String idea : List.of(f.scoredId(), f.trackedId()))
                                assertEquals(
                                        1,
                                        assignments.findByInnovation_Id(idea).size(),
                                        "mỗi sáng kiến chỉ thuộc một hội đồng Khoa");
                        });
    }

    @Test
    void schoolDecisionsAreAuthorizedAndSerialized() throws Exception {
        var f = fixture();
        login(f);
        var created = councils.createDepartmentCouncil(request(f));
        new TransactionTemplate(transactions)
                .executeWithoutResult(
                        tx -> {
                            councilRepository
                                    .findById(created.id())
                                    .orElseThrow()
                                    .setStatus(CouncilStatus.COMPLETED);
                            ideas.findById(f.scoredId())
                                    .orElseThrow()
                                    .setStatus(InnovationStatus.KHOA_APPROVED);
                        });
        assertThrows(
                fit.iuh.shared.exception.AppException.class,
                () -> school.decide(f.scoredId(), new SchoolDecisionRequest(true, null)));
        new TransactionTemplate(transactions)
                .executeWithoutResult(
                        tx ->
                                assertEquals(
                                        InnovationStatus.KHOA_APPROVED,
                                        ideas.findById(f.scoredId()).orElseThrow().getStatus()));
    }

    @Test
    void fullWorkflowScoresClosesAndRecognizesAtSchool() {
        var f = fixture();
        login(f);
        String criterionId =
                new TransactionTemplate(transactions)
                        .execute(
                                tx -> {
                                    var decision =
                                            InnovationDecision.builder()
                                                    .title("Workflow criteria")
                                                    .build();
                                    em.persist(decision);
                                    var criterion =
                                            ScoringCriteria.builder()
                                                    .name("Overall")
                                                    .maxScore(100)
                                                    .innovationDecision(decision)
                                                    .build();
                                    em.persist(criterion);
                                    decision.getScoringCriteria().add(criterion);
                                    em.find(InnovationRound.class, f.roundId())
                                            .setInnovationDecision(decision);
                                    return criterion.getId();
                                });
        var created = councils.createDepartmentCouncil(request(f));
        assertThrows(
                fit.iuh.shared.exception.AppException.class,
                () -> councils.completeCouncil(created.id()));
        List<String> scoredIds =
                new TransactionTemplate(transactions)
                        .execute(
                                tx ->
                                        assignments.findByCouncil_Id(created.id()).stream()
                                                .filter(ci -> ci.getInnovation().isScore())
                                                .map(ci -> ci.getInnovation().getId())
                                                .toList());
        List<String> logins =
                new TransactionTemplate(transactions)
                        .execute(
                                tx ->
                                        f.members().stream()
                                                .map(
                                                        m ->
                                                                em.find(User.class, m.userId())
                                                                        .getPersonalId())
                                                .toList());
        var json = new ObjectMapper();
        for (int n = 0; n < scoredIds.size(); n++) {
            int points = n < 6 ? 80 : 79;
            var content =
                    json.readTree(
                            "{\"criteriaScores\":[{\"id\":\""
                                    + criterionId
                                    + "\",\"score\":"
                                    + points
                                    + "}],\"strengths\":\"Ưu\",\"weaknesses\":\"Hạn chế\",\"recommendations\":\"Kiến nghị\"}");
            for (String person : logins) {
                SecurityContextHolder.getContext()
                        .setAuthentication(
                                new TestingAuthenticationToken(person, "test", "ROLE_ADMIN"));
                councils.scoreInnovation(
                        created.id(),
                        scoredIds.get(n),
                        new CouncilScoreRequest(points, null, content));
            }
        }
        login(f);
        assertEquals(
                new fit.iuh.innovation.dto.response.council.CouncilProgress(6, 6, 0, 1),
                councils.getCouncil(created.id()).progress());
        councils.completeCouncil(created.id());
        assertEquals(
                6,
                school.pending(f.roundId(), f.departmentId(), null, PageRequest.of(0, 10))
                        .getTotalElements());
        assertThrows(
                fit.iuh.shared.exception.AppException.class,
                () -> school.decide(scoredIds.getFirst(), new SchoolDecisionRequest(true, null)));
        assertEquals(
                new fit.iuh.innovation.dto.response.council.CouncilProgress(6, 6, 0, 1),
                councils.getCouncil(created.id()).progress());
    }
}
