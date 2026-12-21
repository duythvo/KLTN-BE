package fit.iuh.innovation.service.form.marker;

import static org.junit.jupiter.api.Assertions.*;

import fit.iuh.innovation.dto.request.form.*;
import fit.iuh.innovation.entity.*;
import fit.iuh.innovation.entity.enums.*;
import fit.iuh.shared.entity.*;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.repository.user.UserRepository;
import jakarta.persistence.EntityManager;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ContextConfiguration;
import tools.jackson.databind.ObjectMapper;

@DataJpaTest(
        properties = {
            "spring.datasource.url=jdbc:h2:mem:sources;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE,USER,YEAR",
            "spring.datasource.driver-class-name=org.h2.Driver",
            "spring.datasource.username=sa",
            "spring.datasource.password=",
            "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
            "spring.jpa.properties.hibernate.type.json_format_mapper=org.hibernate.type.format.jackson.Jackson3JsonFormatMapper",
            "spring.jpa.hibernate.ddl-auto=create-drop",
            "spring.jpa.show-sql=false",
            "spring.flyway.enabled=false"
        })
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ContextConfiguration(classes = TemplateSourceResolverPersistenceTest.Config.class)
class TemplateSourceResolverPersistenceTest {
    @Configuration
    @EntityScan(basePackageClasses = {Innovation.class, User.class})
    @EnableJpaRepositories(basePackageClasses = UserRepository.class)
    @Import(TemplateSourceResolver.class)
    static class Config {
        @Bean
        ObjectMapper mapper() {
            return new ObjectMapper();
        }
    }

    @Autowired EntityManager em;
    @Autowired TemplateSourceResolver resolver;
    @Autowired ObjectMapper json;
    User admin;
    Department department;
    InnovationRound round;
    Role adminRole, teacherRole;

    @BeforeEach
    void setup() {
        adminRole = Role.builder().name("ADMIN").build();
        em.persist(adminRole);
        teacherRole = Role.builder().name("GIANG_VIEN").build();
        em.persist(teacherRole);
        department = Department.builder().departmentName("Faculty").departmentCode("F1").build();
        em.persist(department);
        admin = user("admin", "Admin", adminRole, department);
        round =
                InnovationRound.builder()
                        .name("Round")
                        .innovationRoundStatus(InnovationRoundStatus.ACTIVE)
                        .acedamicYear("2026-2027")
                        .build();
        em.persist(round);
        login(admin);
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    void login(User u) {
        SecurityContextHolder.getContext()
                .setAuthentication(
                        new TestingAuthenticationToken(
                                u.getPersonalId(),
                                "test",
                                "ROLE_" + u.getRoles().iterator().next().getName()));
    }

    User user(String id, String name, Role role, Department d) {
        var user =
                User.builder()
                        .personalId(id)
                        .fullName(name)
                        .department(d)
                        .roles(Set.of(role))
                        .build();
        em.persist(user);
        return user;
    }

    TemplateVersion version(String name, String fields) {
        var template = FormTemplate.builder().name(name).innovationRound(round).build();
        em.persist(template);
        var version =
                TemplateVersion.builder()
                        .formTemplate(template)
                        .versionNumber(1)
                        .fileKey(name + ".docx")
                        .fieldsV2Json(fields)
                        .build();
        em.persist(version);
        return version;
    }

    Innovation innovation(String name, User author, boolean scored) {
        var innovation =
                Innovation.builder()
                        .innovationName(name)
                        .user(author)
                        .createdBy(author.getPersonalId())
                        .status(InnovationStatus.KHOA_APPROVED)
                        .isScore(scored)
                        .innovationRound(round)
                        .createdAt(new Date())
                        .build();
        em.persist(innovation);
        return innovation;
    }

    @Test
    @SuppressWarnings("unchecked")
    void tenInnovationsKeepAuthorsReferencesScoresAndNotesOnTheSameRows() {
        var source =
                version(
                        "Source",
                        json.writeValueAsString(
                                List.of(
                                        Map.of(
                                                "name",
                                                "description",
                                                "label",
                                                "Description",
                                                "type",
                                                "text",
                                                "confidence",
                                                1))));
        var criteria = ScoringCriteria.builder().name("Parent").maxScore(100).build();
        var decision =
                InnovationDecision.builder()
                        .scoringCriteria(new HashSet<>(List.of(criteria)))
                        .build();
        criteria.setInnovationDecision(decision);
        em.persist(decision);
        round.setInnovationDecision(decision);
        var council =
                Council.builder()
                        .code("HD-F1")
                        .name("Faculty council")
                        .reviewCouncilLevelEnum(ReviewCouncilLevelEnum.KHOA)
                        .status(CouncilStatus.COMPLETED)
                        .innovationRound(round)
                        .build();
        em.persist(council);
        var member =
                CouncilMember.builder()
                        .council(council)
                        .user(admin)
                        .role(CouncilRole.UY_VIEN)
                        .build();
        em.persist(member);
        council.getCouncilMembers().add(member);
        List<Innovation> innovations = new ArrayList<>();
        for (int n = 0; n < 10; n++) {
            var innovation =
                    innovation(
                            "Idea " + n,
                            user("author" + n, "Author " + n, teacherRole, department),
                            true);
            innovations.add(innovation);
            for (int c = 0; c < 2; c++) {
                var co =
                        CoInnovation.builder()
                                .innovation(innovation)
                                .coInnovatorFullName("Co " + n + "-" + c)
                                .build();
                em.persist(co);
                innovation.getCoInnovation().add(co);
            }
            em.persist(CouncilInnovation.builder().council(council).innovation(innovation).build());
            em.persist(
                    ReviewScore.builder()
                            .councilMember(member)
                            .innovation(innovation)
                            .actualScore(80 + n)
                            .content(
                                    json.readTree(
                                            "{\"criteriaScores\":[{\"id\":\""
                                                    + criteria.getId()
                                                    + "\",\"subCriteriaScores\":[{\"id\":\"a\",\"score\":40},{\"id\":\"b\",\"score\":"
                                                    + (40 + n)
                                                    + "}]}]}"))
                            .build());
            em.persist(
                    GeneratedDocument.builder()
                            .formTemplate(source.getFormTemplate())
                            .templateVersion(source)
                            .innovation(innovation)
                            .createdAt(new Date())
                            .inputValuesJson(
                                    json.writeValueAsString(
                                            Map.of("description", "Description " + n)))
                            .build());
        }
        innovation("Unscored", user("other", "Other", teacherRole, department), false);
        String schema =
                """
          [{"name":"ideas","label":"Ideas","type":"table","confidence":1,
            "source":{"kind":"innovations","isScore":true,"statuses":["KHOA_APPROVED"]},"columns":[
            {"name":"authors","label":"Authors","type":"textarea","confidence":1,"source":{"kind":"innovation","key":"authors"}},
            {"name":"name","label":"Name","type":"text","confidence":1,"source":{"kind":"innovation","key":"innovationName"}},
            {"name":"score","label":"Score","type":"number","confidence":1,"source":{"kind":"score","key":"total"}},
            {"name":"parent","label":"Parent","type":"number","confidence":1,"source":{"kind":"score","key":"criterion","criterionId":"CRITERION"}},
            {"name":"description","label":"Description","type":"text","confidence":1,"source":{"kind":"reference","templateId":"SOURCE","paths":["description"]}},
            {"name":"note","label":"Note","type":"text","confidence":1}]}]
          """
                        .replace("SOURCE", source.getFormTemplate().getId())
                        .replace("CRITERION", criteria.getId());
        var report = version("Report", schema);
        em.flush();
        em.clear();
        var result =
                resolver.resolve(
                        em.find(TemplateVersion.class, report.getId()),
                        Map.of("ideas", List.of(Map.of("name", "FORGED", "score", 999))),
                        new SourceContext(null, round.getId(), null, null));
        var rows = (List<Map<String, Object>>) result.values().get("ideas");
        assertEquals(10, rows.size());
        assertTrue(result.warnings().isEmpty(), result.warnings().toString());
        for (var row : rows) {
            int index = Integer.parseInt(((String) row.get("name")).substring(5));
            assertTrue(((String) row.get("authors")).contains("Author " + index));
            assertTrue(((String) row.get("authors")).contains("Co " + index + "-1"));
            assertEquals(80 + index, ((Number) row.get("score")).intValue());
            assertEquals(80 + index, ((Number) row.get("parent")).intValue());
            assertEquals("Description " + index, row.get("description"));
            row.put("note", "Note " + index);
        }
        var sourceDocument =
                em.createQuery(
                                "select d from GeneratedDocument d where d.innovation.id=:id",
                                GeneratedDocument.class)
                        .setParameter("id", innovations.getFirst().getId())
                        .getSingleResult();
        sourceDocument.setInputValuesJson(
                json.writeValueAsString(Map.of("description", "Changed")));
        var refreshed =
                resolver.resolve(
                        em.find(TemplateVersion.class, report.getId()),
                        result.values(),
                        result.context());
        var refreshedRows = (List<Map<String, Object>>) refreshed.values().get("ideas");
        for (var row : refreshedRows) {
            int index = Integer.parseInt(((String) row.get("name")).substring(5));
            assertEquals("Note " + index, row.get("note"));
            if (index == 0) assertEquals("Changed", row.get("description"));
        }
        assertEquals(10, new HashSet<>(refreshed.context().rowBindings().get("ideas")).size());
        assertFalse(resolver.catalog(round.getId()).criteria().isEmpty());
    }

    @Test
    void levelScoresAreResolvedFromTheRoundDefinitionForWordExports() {
        var criterion =
                ScoringCriteria.builder()
                        .name("One level")
                        .maxScore(100)
                        .scoringMode("LEVEL")
                        .build();
        var decision =
                InnovationDecision.builder()
                        .scoringCriteria(new HashSet<>(List.of(criterion)))
                        .build();
        criterion.setInnovationDecision(decision);
        var level =
                SubCriteria.builder()
                        .name("Selected level")
                        .maxScore(90)
                        .scoringCriteria(criterion)
                        .build();
        criterion.getSubCriteria().add(level);
        em.persist(decision);
        round.setInnovationDecision(decision);
        var idea =
                innovation("Level idea", user("author", "Author", teacherRole, department), true);
        var council =
                Council.builder()
                        .code("LEVEL")
                        .name("Level council")
                        .reviewCouncilLevelEnum(ReviewCouncilLevelEnum.KHOA)
                        .status(CouncilStatus.COMPLETED)
                        .innovationRound(round)
                        .build();
        em.persist(council);
        var member =
                CouncilMember.builder()
                        .user(admin)
                        .role(CouncilRole.CHU_TICH)
                        .council(council)
                        .build();
        em.persist(member);
        council.getCouncilMembers().add(member);
        em.persist(CouncilInnovation.builder().council(council).innovation(idea).build());
        em.persist(
                ReviewScore.builder()
                        .councilMember(member)
                        .innovation(idea)
                        .actualScore(90)
                        .content(
                                json.readTree(
                                        "{\"criteriaScores\":[{\"id\":\""
                                                + criterion.getId()
                                                + "\",\"selectedLevelId\":\""
                                                + level.getId()
                                                + "\"}]}"))
                        .build());
        var report =
                version(
                        "Level report",
                        "[{\"name\":\"points\",\"label\":\"Points\",\"type\":\"number\",\"confidence\":1,\"source\":{\"kind\":\"score\",\"key\":\"criterion\",\"criterionId\":\""
                                + criterion.getId()
                                + "\"}}]");
        em.flush();
        var resolved =
                resolver.resolve(
                        report,
                        Map.of(),
                        new SourceContext(idea.getId(), round.getId(), null, null));
        assertTrue(resolved.warnings().isEmpty(), resolved.warnings().toString());
        assertEquals(90, ((Number) resolved.values().get("points")).intValue());
    }

    @Test
    void facultyCannotSelectAnotherFacultyAndMissingReferenceIsReported() {
        var facultyRole = Role.builder().name("QUAN_TRI_VIEN_KHOA").build();
        em.persist(facultyRole);
        var head = user("head", "Head", facultyRole, department);
        var other = Department.builder().departmentName("Other faculty").build();
        em.persist(other);
        var source =
                version(
                        "Source",
                        json.writeValueAsString(
                                List.of(
                                        Map.of(
                                                "name",
                                                "text",
                                                "label",
                                                "Text",
                                                "type",
                                                "text",
                                                "confidence",
                                                1))));
        var idea = innovation("Only one", user("author", "Author", teacherRole, department), true);
        var report =
                version(
                        "Missing",
                        json.writeValueAsString(
                                List.of(
                                        Map.of(
                                                "name",
                                                "ref",
                                                "label",
                                                "Reference",
                                                "required",
                                                true,
                                                "type",
                                                "text",
                                                "confidence",
                                                1,
                                                "source",
                                                Map.of(
                                                        "kind",
                                                        "reference",
                                                        "templateId",
                                                        source.getFormTemplate().getId(),
                                                        "paths",
                                                        List.of("text"))))));
        em.flush();
        login(head);
        assertThrows(
                AppException.class,
                () ->
                        resolver.resolve(
                                report,
                                Map.of(),
                                new SourceContext(null, round.getId(), other.getId(), null)));
        var result =
                resolver.resolve(
                        report,
                        Map.of("ref", "FORGED"),
                        new SourceContext(idea.getId(), round.getId(), null, null));
        assertNull(result.values().get("ref"));
        assertEquals(1, result.warnings().size());
        assertTrue(result.warnings().getFirst().required());
    }
}
