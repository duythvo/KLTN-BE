package fit.iuh.evaluation.runner;

import fit.iuh.evaluation.engine.enums.DisciplineSeverity;
import fit.iuh.evaluation.entity.DisciplineRecord;
import fit.iuh.evaluation.entity.PartyCell;
import fit.iuh.evaluation.repository.DisciplineRecordRepository;
import fit.iuh.evaluation.repository.PartyCellRepository;
import fit.iuh.shared.entity.Department;
import fit.iuh.shared.entity.Role;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.repository.department.DepartmentRepository;
import fit.iuh.shared.repository.user.RoleRepository;
import fit.iuh.shared.repository.user.UserRepository;
import fit.iuh.shared.runner.AdminUserInitializer;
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
@org.springframework.context.annotation.Profile("!demo")
@Order(5)
@RequiredArgsConstructor
@Slf4j
public class EvaluationDataResetRunner implements CommandLineRunner {

    private final EntityManager entityManager;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final DepartmentRepository departmentRepository;
    private final PartyCellRepository partyCellRepository;
    private final DisciplineRecordRepository disciplineRecordRepository;
    private final AdminUserInitializer adminUserInitializer;
    private final fit.iuh.evaluation.history.AchievementRecordRepository achievementRecordRepository;

    @org.springframework.beans.factory.annotation.Value("${app.test-tools.enabled:false}")
    private boolean seedDemoData;

    @Override
    @Transactional
    public void run(String... args) {
        if (!seedDemoData) return; // demo accounts (Password123!) and demo period are dev-only
        log.info("==> Checking Evaluation Environment Setup...");
        try {
            adminUserInitializer.run();
            ensureDemoAccountsAndPeriod();
        } catch (Exception e) {
            log.error("Failed in EvaluationDataResetRunner: {}", e.getMessage(), e);
        }
    }

    @Transactional
    public void resetAllEvaluationData() {
        log.info("==> RESETTING ALL EES EVALUATION DATA & PURGING OBSOLETE USERS (Preserving Innovation INV_*)...");
        try {
            // 1. Find all ees_% tables that actually exist in the public schema
            @SuppressWarnings("unchecked")
            List<String> existingEesTables = entityManager.createNativeQuery(
                    "SELECT table_name FROM information_schema.tables " +
                    "WHERE table_schema = 'public' AND table_name LIKE 'ees_%'"
            ).getResultList();

            log.info("==> Found {} existing EES tables: {}", existingEesTables.size(), existingEesTables);

            try {
                entityManager.createNativeQuery("UPDATE users SET party_cell_id = NULL").executeUpdate();
            } catch (Exception e) {
                log.warn("Could not nullify party_cell_id: {}", e.getMessage());
            }

            if (!existingEesTables.isEmpty()) {
                String truncateSql = "TRUNCATE TABLE " + String.join(", ", existingEesTables) + " CASCADE";
                log.info("Executing: {}", truncateSql);
                entityManager.createNativeQuery(truncateSql).executeUpdate();
                log.info("==> All existing EES tables truncated successfully.");
            }
        } catch (Exception ex) {
            log.error("Error during truncate EES tables: {}", ex.getMessage());
        }

        // 2. Clean users: Keep ONLY users related to Innovation or predefined system accounts
        try {
            log.info("==> Identifying users required by Innovation module...");
            Set<String> keptUserIds = new HashSet<>();

            // A. Predefined standard admin/innovation personas
            try {
                List<?> predefinedIds = entityManager.createNativeQuery(
                        "SELECT user_id FROM users WHERE personal_id IN (" +
                        "'admin', 'superadmin', '00000001', 'giangvien', 'tv_hoidong', 'qtv_khoa', " +
                        "'qtv_qlkh', '01002001', '01003001', '01003002', '02001001', '01004001')"
                ).getResultList();
                for (Object obj : predefinedIds) {
                    if (obj != null) keptUserIds.add(obj.toString());
                }
            } catch (Exception pe) {
                log.warn("Could not query predefined users: {}", pe.getMessage());
            }

            // Check existing tables in public schema that actually have a user_id column
            @SuppressWarnings("unchecked")
            List<String> tablesWithUserId = entityManager.createNativeQuery(
                    "SELECT table_name FROM information_schema.columns " +
                    "WHERE table_schema = 'public' AND column_name = 'user_id'"
            ).getResultList();

            String[] candidateTables = {
                    "innovations", "co_innovations", "co_innovation",
                    "council_members", "council_member",
                    "digital_signatures", "digital_signature",
                    "user_signature_profiles", "user_signature_profile"
            };
            for (String table : candidateTables) {
                if (tablesWithUserId.contains(table)) {
                    try {
                        List<?> userIds = entityManager.createNativeQuery(
                                "SELECT DISTINCT user_id FROM " + table + " WHERE user_id IS NOT NULL"
                        ).getResultList();
                        for (Object obj : userIds) {
                            if (obj != null) keptUserIds.add(obj.toString());
                        }
                        log.info("==> Added kept users from {}: found {}", table, userIds.size());
                    } catch (Exception te) {
                        log.warn("Could not query user_id from {}: {}", table, te.getMessage());
                    }
                }
            }

            log.info("==> Total users preserved for Innovation & System: {}", keptUserIds.size());

            if (!keptUserIds.isEmpty()) {
                // Delete user_roles for non-kept users
                int deletedRoles = entityManager.createNativeQuery(
                        "DELETE FROM user_roles WHERE user_id NOT IN (:keptIds)"
                ).setParameter("keptIds", keptUserIds).executeUpdate();

                // Delete obsolete users
                int deletedUsers = entityManager.createNativeQuery(
                        "DELETE FROM users WHERE user_id NOT IN (:keptIds)"
                ).setParameter("keptIds", keptUserIds).executeUpdate();

                log.info("==> Successfully purged {} obsolete users and {} roles associations.", deletedUsers, deletedRoles);
            }
        } catch (Exception ue) {
            log.error("Error cleaning obsolete users: {}", ue.getMessage(), ue);
        }

        // 3. Ensure Innovation standard accounts exist
        try {
            adminUserInitializer.run();
        } catch (Exception ie) {
            log.error("Could not run adminUserInitializer: {}", ie.getMessage());
        }

        // 4. Ensure fresh demo accounts and default open evaluation period
        ensureDemoAccountsAndPeriod();
    }

    public Map<String, Object> getUsersSummary() {
        Map<String, Object> result = new LinkedHashMap<>();
        List<?> count = entityManager.createNativeQuery("SELECT count(*) FROM users").getResultList();
        result.put("totalUsers", count.isEmpty() ? 0 : count.get(0));

        List<?> users = entityManager.createNativeQuery(
                "SELECT personal_id, full_name, email FROM users ORDER BY personal_id"
        ).getResultList();
        result.put("users", users);
        return result;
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

        seedEmulationHistory(cntt);

        // 4-5. Không tự tạo đợt đánh giá: đợt do Phòng TCHC tạo (bản nháp) rồi bấm "Mở đợt".
        // Trước đây đợt 2024-2025 bị tạo + ép OPEN mỗi lần khởi động, khiến UI luôn báo "Đang diễn ra".

        // 6. Ensure Test Discipline Record for 00000001 (Kỷ luật Khiển trách để kiểm thử)
        userRepository.findByPersonalId("00000001").ifPresent(seedAdmin -> {
            if (disciplineRecordRepository.findByUserId(seedAdmin.getId()).isEmpty()) {
                disciplineRecordRepository.save(DisciplineRecord.builder()
                        .userId(seedAdmin.getId())
                        .departmentId(cntt.getId())
                        .decisionNumber("412/QĐ-ĐHCN")
                        .disciplineLevel(DisciplineSeverity.REPRIMAND)
                        .effectiveFrom(LocalDate.of(2024, 11, 15))
                        .effectiveTo(LocalDate.of(2025, 11, 15))
                        .reason("Vi phạm quy chế quản lý hồ sơ và giờ giấc làm việc")
                        .issuedBy("Hiệu trưởng Trường Đại học Công nghiệp TP.HCM")
                        .build());
                log.info("==> Seeded test discipline record for user 00000001 (Khiển trách)");
            }
        });

        log.info("==> Demo accounts ready!");
    }

    /** Sample "Lịch sử thi đua" (3 past years) for every CNTT staff member who has none yet — imported by TC-HC, verified. */
    private void seedEmulationHistory(Department cntt) {
        // kind, year, code, decision number, decision date
        String[][] rows = {
                {"RATING", "2022-2023", "HOAN_THANH_TOT_NHIEM_VU", "1520/QĐ-ĐHCN", "2023-08-15"},
                {"RATING", "2023-2024", "HOAN_THANH_XUAT_SAC_NHIEM_VU", "1488/QĐ-ĐHCN", "2024-08-12"},
                {"RATING", "2024-2025", "HOAN_THANH_XUAT_SAC_NHIEM_VU", "1502/QĐ-ĐHCN", "2025-08-14"},
                {"TITLE", "2022-2023", "LAO_DONG_TIEN_TIEN", "1611/QĐ-ĐHCN", "2023-08-25"},
                {"TITLE", "2023-2024", "LAO_DONG_TIEN_TIEN", "1590/QĐ-ĐHCN", "2024-08-23"},
                {"TITLE", "2024-2025", "CHIEN_SI_THI_DUA_CO_SO", "1605/QĐ-ĐHCN", "2025-08-26"},
                {"AWARD", "2024-2025", "GIAY_KHEN_HIEU_TRUONG", "1606/QĐ-ĐHCN", "2025-08-26"},
        };
        java.time.Instant now = java.time.Instant.now();
        for (User u : userRepository.findByDepartment_Id(cntt.getId())) {
            if (!achievementRecordRepository.findByUserIdOrderByAcademicYearDescCreatedAtAsc(u.getId()).isEmpty()) continue;
            for (String[] r : rows) {
                var code = fit.iuh.evaluation.history.AchievementCode.valueOf(r[2]);
                achievementRecordRepository.save(fit.iuh.evaluation.history.AchievementRecord.builder()
                        .subjectType(fit.iuh.evaluation.history.AchievementRecord.SubjectType.PERSON)
                        .userId(u.getId()).kind(fit.iuh.evaluation.history.AchievementRecord.Kind.valueOf(r[0]))
                        .academicYear(r[1]).code(code).content(code.getLabel())
                        .decisionNumber(r[3]).decisionDate(java.time.LocalDate.parse(r[4]))
                        .issuingAuthority("Trường Đại học Công nghiệp TP.HCM")
                        .source(fit.iuh.evaluation.history.AchievementRecord.Source.TCHC_IMPORT)
                        .status(fit.iuh.evaluation.history.AchievementRecord.Status.VERIFIED)
                        .createdAt(now).updatedAt(now).build());
            }
        }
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

