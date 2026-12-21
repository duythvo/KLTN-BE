package fit.iuh.innovation.repository.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;

import fit.iuh.innovation.entity.DuplicateCheck;
import fit.iuh.innovation.entity.Innovation;
import fit.iuh.innovation.entity.InnovationRound;
import fit.iuh.innovation.entity.enums.InnovationStatus;
import fit.iuh.shared.entity.User;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.test.context.ContextConfiguration;

/** Lượt đêm lấy đúng sáng kiến chưa có kết quả (PENDING từng bị bỏ sót → kẹt "Đang tìm"). */
@DataJpaTest(
        showSql = false,
        properties = {
            "spring.datasource.url=jdbc:h2:mem:duplicate-retry;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE,USER,YEAR",
            "spring.datasource.driver-class-name=org.h2.Driver",
            "spring.datasource.username=sa",
            "spring.datasource.password=",
            "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
            "spring.jpa.hibernate.ddl-auto=create-drop"
        })
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ContextConfiguration(classes = DuplicateCheckRetryQueryTest.Config.class)
class DuplicateCheckRetryQueryTest {
    @Configuration
    @EntityScan(basePackageClasses = {Innovation.class, User.class, DuplicateCheck.class})
    @EnableJpaRepositories(basePackageClasses = DuplicateCheckRepository.class)
    static class Config {}

    @Autowired EntityManager em;
    @Autowired DuplicateCheckRepository checks;

    InnovationRound round() {
        var r = new InnovationRound();
        em.persist(r);
        return r;
    }

    String idea(
            InnovationRound round, InnovationStatus status, DuplicateCheck.Status check, int day) {
        Innovation i = Innovation.builder().innovationRound(round).status(status).build();
        em.persist(i);
        if (check != null) {
            var c = new DuplicateCheck();
            c.setInnovationId(i.getId());
            c.setStatus(check);
            c.setCheckDay(LocalDate.of(2026, 12, day));
            em.persist(c);
        }
        return i.getId();
    }

    @Test
    void submitOrderIsBySubmittedAt() {
        String[] ids = new String[3];
        long[] submitted = {2_000, 3_000, 1_000};
        for (int k = 0; k < 3; k++) {
            Innovation i = Innovation.builder().status(InnovationStatus.SUBMITTED).build();
            i.setSubmittedAt(new java.util.Date(submitted[k]));
            em.persist(i);
            ids[k] = i.getId();
        }
        em.flush();
        assertEquals(List.of(ids[2], ids[0], ids[1]), checks.idsInSubmitOrder(List.of(ids)));
    }

    @Test
    void retriesEverythingNotDoneOldestAttemptFirst() {
        var open = round();
        var ended = round();
        String failed =
                idea(open, InnovationStatus.PENDING_KHOA_REVIEW, DuplicateCheck.Status.FAILED, 20);
        String limited = idea(open, InnovationStatus.SUBMITTED, DuplicateCheck.Status.LIMITED, 19);
        String stuck = idea(open, InnovationStatus.SUBMITTED, DuplicateCheck.Status.PENDING, 18);
        String recognized =
                idea(ended, InnovationStatus.FINAL_APPROVED, DuplicateCheck.Status.FAILED, 17);
        String textOnly =
                idea(open, InnovationStatus.SUBMITTED, DuplicateCheck.Status.TEXT_ONLY, 16);
        String never = idea(open, InnovationStatus.SUBMITTED, null, 0);
        idea(open, InnovationStatus.SUBMITTED, DuplicateCheck.Status.DONE, 1);
        idea(open, InnovationStatus.DRAFT, null, 0);
        idea(open, InnovationStatus.KHOA_REJECTED, DuplicateCheck.Status.FAILED, 1);
        idea(ended, InnovationStatus.SUBMITTED, DuplicateCheck.Status.FAILED, 1);
        em.flush();

        assertEquals(
                List.of(never, textOnly, recognized, stuck, limited, failed),
                checks.idsToRetry(
                        List.of(
                                InnovationStatus.DRAFT,
                                InnovationStatus.KHOA_REJECTED,
                                InnovationStatus.TRUONG_REJECTED),
                        InnovationStatus.FINAL_APPROVED,
                        List.of(ended.getId(), "-"),
                        PageRequest.of(0, 50)));
        assertEquals(List.of(stuck), checks.idsByStatus(DuplicateCheck.Status.PENDING));
    }
}
