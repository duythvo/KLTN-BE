package fit.iuh.evaluation.runner;

import fit.iuh.evaluation.entity.EvaluationPeriod;
import fit.iuh.evaluation.entity.PartyCell;
import fit.iuh.evaluation.entity.RuleSet;
import fit.iuh.evaluation.entity.enums.PeriodStatus;
import fit.iuh.evaluation.repository.EvaluationPeriodRepository;
import fit.iuh.evaluation.repository.PartyCellRepository;
import fit.iuh.evaluation.repository.RuleSetRepository;
import fit.iuh.shared.entity.Department;
import fit.iuh.shared.entity.Role;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.repository.department.DepartmentRepository;
import fit.iuh.shared.repository.user.RoleRepository;
import fit.iuh.shared.repository.user.UserRepository;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.*;

@Component
@Order(5)
@RequiredArgsConstructor
@Slf4j
public class EvaluationDataResetRunner implements CommandLineRunner {

    private final EntityManager entityManager;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final DepartmentRepository departmentRepository;
    private final PartyCellRepository partyCellRepository;
    private final EvaluationPeriodRepository periodRepository;
    private final RuleSetRepository ruleSetRepository;

    @Override
    @Transactional
    public void run(String... args) {
        log.info("==> Checking Evaluation Environment Setup...");
        try {
            ensureDemoAccountsAndPeriod();
        } catch (Exception e) {
            log.error("Failed in EvaluationDataResetRunner: {}", e.getMessage(), e);
        }
    }

    @Transactional
    public void resetAllEvaluationData() {
        log.info("==> RESETTING ALL EES EVALUATION DATA (Preserving Innovation INV_*)...");
        try {
            entityManager.createNativeQuery("UPDATE users SET party_cell_id = NULL").executeUpdate();

            String[] eesTables = {
                    "ees_ballots",
                    "ees_vote_participations",
                    "ees_vote_candidates",
                    "ees_vote_sessions",
                    "ees_council_reviews",
                    "ees_emulation_decisions",
                    "ees_emulation_nominations",
                    "ees_emulation_dossiers",
                    "ees_unit_evaluations",
                    "ees_party_cell_reviews",
                    "ees_personal_evaluations",
                    "ees_monthly_ratings",
                    "ees_discipline_records",
                    "ees_service_periods",
                    "ees_historical_awards",
                    "ees_personal_cvs",
                    "ees_unit_meeting_minutes",
                    "ees_rule_sets",
                    "ees_evaluation_periods",
                    "ees_party_cells"
            };

            for (String table : eesTables) {
                try {
                    entityManager.createNativeQuery("TRUNCATE TABLE " + table + " CASCADE").executeUpdate();
                } catch (Exception te) {
                    log.warn("Table {} could not be truncated (might not exist): {}", table, te.getMessage());
                }
            }
            log.info("==> EES tables truncated successfully.");
        } catch (Exception ex) {
            log.error("Error during truncate EES tables: {}", ex.getMessage());
        }

        ensureDemoAccountsAndPeriod();
    }

    @Transactional
    public void ensureDemoAccountsAndPeriod() {
        PasswordEncoder encoder = new BCryptPasswordEncoder(10);
        Department cntt = departmentRepository.findByDepartmentCode("CNTT").orElseGet(() ->
                departmentRepository.save(Department.builder()
                        .departmentCode("CNTT")
                        .departmentName("Khoa Công nghệ Thông tin")
                        .build())
        );

        // 1. Ensure Roles exist
        String[][] roles = {
                {"GIANG_VIEN", "Giảng viên"},
                {"USER", "Người dùng hệ thống"},
                {"BI_THU_CHI_BO", "Bí thư Chi bộ"},
                {"TRUONG_KHOA", "Trưởng khoa"},
                {"TRUONG_DON_VI", "Trưởng đơn vị"},
                {"THU_KY", "Thư ký hội đồng"},
                {"THU_KY_DON_VI", "Thư ký đơn vị"},
                {"QUAN_TRI_VIEN_KHOA", "Quản trị viên khoa"},
                {"ADMIN_TCHC", "Quản trị viên Ban TCHC"},
                {"TV_HOI_DONG_TRUONG", "Thành viên hội đồng trường"},
                {"ADMIN", "Quản trị viên hệ thống"},
                {"QUAN_TRI_VIEN_HE_THONG", "Quản trị viên hệ thống"}
        };
        for (String[] r : roles) {
            if (!roleRepository.existsById(r[0])) {
                roleRepository.save(Role.builder().name(r[0]).description(r[1]).build());
            }
        }

        // 2. Party Cell
        PartyCell partyCell = partyCellRepository.findByCode("CB_CNTT").orElseGet(() ->
                partyCellRepository.save(PartyCell.builder()
                        .code("CB_CNTT")
                        .name("Chi bộ Khoa Công nghệ Thông tin")
                        .description("Chi bộ Đảng bộ Khoa CNTT - Trường ĐH Công nghiệp TP.HCM")
                        .build())
        );

        // 3. Demo Users
        // gv_normal
        createOrUpdateUser("gv_normal", "Password123!", "ThS. Nguyễn Văn Thường (GV)",
                "gv_normal@iuh.edu.vn", "0901000001", cntt,
                getRoles("GIANG_VIEN", "USER"), false, false, null, encoder);

        // gv_dangvien
        createOrUpdateUser("gv_dangvien", "Password123!", "TS. Trần Thị Đảng Viên (ĐV)",
                "gv_dangvien@iuh.edu.vn", "0901000002", cntt,
                getRoles("GIANG_VIEN", "USER"), false, true, partyCell.getId(), encoder);

        // bithu_chibo
        User bithu = createOrUpdateUser("bithu_chibo", "Password123!", "Đ/c Lê Văn Bí Thư (Chi bộ)",
                "bithu_chibo@iuh.edu.vn", "0901000003", cntt,
                getRoles("BI_THU_CHI_BO", "GIANG_VIEN", "USER"), false, true, partyCell.getId(), encoder);

        // Update secretary on PartyCell
        partyCell.setSecretaryId(bithu.getId());
        partyCellRepository.save(partyCell);

        // truongkhoa_cntt
        createOrUpdateUser("truongkhoa_cntt", "Password123!", "PGS.TS. Phạm Văn Trưởng Khoa",
                "truongkhoa_cntt@iuh.edu.vn", "0901000004", cntt,
                getRoles("TRUONG_KHOA", "TRUONG_DON_VI", "GIANG_VIEN", "USER"), true, true, partyCell.getId(), encoder);

        // thuky_cntt
        createOrUpdateUser("thuky_cntt", "Password123!", "ThS. Hoàng Thị Thư Ký",
                "thuky_cntt@iuh.edu.vn", "0901000005", cntt,
                getRoles("THU_KY", "THU_KY_DON_VI", "QUAN_TRI_VIEN_KHOA", "USER"), false, false, null, encoder);

        // hoidong_truong
        createOrUpdateUser("hoidong_truong", "Password123!", "GS.TS. Hội Đồng Trường",
                "hoidong_truong@iuh.edu.vn", "0901000006", cntt,
                getRoles("ADMIN_TCHC", "TV_HOI_DONG_TRUONG", "ADMIN", "QUAN_TRI_VIEN_HE_THONG", "USER"), true, true, partyCell.getId(), encoder);

        // 4. Evaluation Period
        String academicYear = "2024-2025";
        EvaluationPeriod period = periodRepository.findByAcademicYear(academicYear).orElseGet(() -> {
            Calendar cal = Calendar.getInstance();
            cal.set(2024, Calendar.SEPTEMBER, 1, 0, 0, 0);
            Date start = cal.getTime();
            cal.set(2027, Calendar.JULY, 10, 23, 59, 59);
            Date personalDl = cal.getTime();
            cal.set(2027, Calendar.JULY, 20, 16, 0, 0);
            Date unitDl = cal.getTime();
            cal.set(2027, Calendar.JULY, 31, 23, 59, 59);
            Date end = cal.getTime();

            return periodRepository.save(EvaluationPeriod.builder()
                    .academicYear(academicYear)
                    .name("Đợt đánh giá & Bình xét thi đua năm học 2024 - 2025")
                    .startDate(start)
                    .personalDeadline(personalDl)
                    .unitDeadline(unitDl)
                    .endDate(end)
                    .status(PeriodStatus.OPEN)
                    .createdBy("SYSTEM")
                    .build());
        });

        // Ensure period is OPEN
        if (period.getStatus() != PeriodStatus.OPEN) {
            period.setStatus(PeriodStatus.OPEN);
            periodRepository.save(period);
        }

        // 5. RuleSet
        if (ruleSetRepository.findByPeriodIdAndIsActiveTrue(period.getId()).isEmpty()) {
            ruleSetRepository.save(RuleSet.builder()
                    .period(period)
                    .ruleVersion("1.0")
                    .isActive(true)
                    .description("Quy chế thi đua khen thưởng năm học 2024 - 2025")
                    .parametersJson("{\"cstdcsRatio\": 0.15, \"minWorkingMonths\": 11, \"minMonthsA\": 10}")
                    .createdBy("SYSTEM")
                    .build());
        }

        log.info("==> Demo accounts and Evaluation Period 2024-2025 ready!");
    }

    private Set<Role> getRoles(String... names) {
        Set<Role> set = new HashSet<>();
        for (String n : names) {
            roleRepository.findById(n).ifPresent(set::add);
        }
        return set;
    }

    private User createOrUpdateUser(String personalId, String password, String fullName, String email,
                                    String phone, Department dept, Set<Role> roles,
                                    boolean isManager, boolean isPartyMember, String partyCellId,
                                    PasswordEncoder encoder) {
        User user = userRepository.findByPersonalId(personalId).orElseGet(() -> User.builder()
                .personalId(personalId)
                .build());

        user.setFullName(fullName);
        user.setEmail(email);
        user.setPhoneNumber(phone);
        user.setPassword(encoder.encode(password));
        user.setDepartment(dept);
        user.setRoles(roles);
        user.setIsManager(isManager);
        user.setIsPartyMember(isPartyMember);
        user.setPartyCellId(partyCellId);
        user.setHireDate(LocalDate.of(2020, 9, 1));
        user.setDisabled(false);

        return userRepository.save(user);
    }
}

