package fit.iuh.innovation.service;

import fit.iuh.innovation.entity.Innovation;
import fit.iuh.innovation.entity.InnovationRound;
import fit.iuh.innovation.entity.enums.InnovationStatus;
import fit.iuh.innovation.repository.innovation.InnovationRepository;
import fit.iuh.innovation.service.innovation.impl.InnovationQueryServiceImpl;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.repository.user.UserRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.test.context.ContextConfiguration;

import static org.junit.jupiter.api.Assertions.*;

/** CSTĐCS chỉ tính sáng kiến được duyệt trong đợt sáng kiến của đúng năm học đang xét. */
@DataJpaTest(showSql = false, properties = {
        "spring.datasource.url=jdbc:h2:mem:innovation-query;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE,USER,YEAR",
        "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect", "spring.jpa.hibernate.ddl-auto=create-drop" })
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ContextConfiguration(classes = InnovationQueryServicePersistenceTest.Config.class)
class InnovationQueryServicePersistenceTest {
    @Configuration
    @EntityScan(basePackageClasses = {Innovation.class, User.class})
    @EnableJpaRepositories(basePackageClasses = {UserRepository.class,
            fit.iuh.shared.repository.department.DepartmentRepository.class, fit.iuh.innovation.repository.AdminAuditRepository.class})
    @Import(InnovationQueryServiceImpl.class)
    static class Config {}

    @Autowired EntityManager em;
    @Autowired InnovationQueryServiceImpl service;

    private User author(String personalId) {
        var u = User.builder().personalId(personalId).fullName("Tác giả " + personalId).build();
        em.persist(u);
        return u;
    }

    private void idea(User author, String year, InnovationStatus status) {
        var round = InnovationRound.builder().name("Đợt " + year).acedamicYear(year).build();
        em.persist(round);
        em.persist(Innovation.builder().innovationName("SK " + year + status).user(author).innovationRound(round).status(status).build());
        em.flush();
    }

    @Test
    void countsOnlyApprovedInnovationOfTheSameAcademicYear() {
        var a = author("SK001");
        idea(a, "2025-2026", InnovationStatus.FINAL_APPROVED);
        idea(a, "2026-2027", InnovationStatus.KHOA_REJECTED);

        assertFalse(service.hasApprovedInnovation(a.getId(), "2026-2027"), "sáng kiến năm trước không được tính");
        assertTrue(service.hasApprovedInnovation(a.getId(), "2025-2026"));
        assertTrue(service.hasApprovedInnovation("sk001", "2025-2026"), "tra theo mã nhân sự, không phân biệt hoa thường");

        idea(a, "2026-2027", InnovationStatus.TRUONG_APPROVED);
        assertTrue(service.hasApprovedInnovation(a.getId(), "2026-2027"));
        assertFalse(service.hasApprovedInnovation(author("SK002").getId(), "2026-2027"), "không tính sáng kiến của người khác");
        assertFalse(service.hasApprovedInnovation(a.getId(), null));
    }
}
