package fit.iuh.shared.runner;

import fit.iuh.shared.constant.PredefinedRole;
import fit.iuh.shared.entity.Department;
import fit.iuh.shared.entity.Role;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.repository.department.DepartmentRepository;
import fit.iuh.shared.repository.user.RoleRepository;
import fit.iuh.shared.repository.user.UserRepository;
import java.util.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Chạy lúc khởi động: bảo đảm có đủ các vai trò chuẩn, các khoa mặc định và tài khoản demo. */
@Component
@org.springframework.context.annotation.Profile("!demo")
@Order(1)
@RequiredArgsConstructor
@Slf4j
public class AdminUserInitializer implements CommandLineRunner {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final DepartmentRepository departmentRepository;

    // tài khoản demo (admin/admin, password123…)
    // chỉ tạo khi bật công cụ phát triển; không bao giờ ở môi trường thật
    @org.springframework.beans.factory.annotation.Value("${app.seed-demo-users:false}")
    private boolean seedDemoUsers;

    // môi trường thật: tài khoản "admin" đầu tiên tạo từ biến môi trường này
    // (BOOTSTRAP_ADMIN_PASSWORD) nếu có đặt
    @org.springframework.beans.factory.annotation.Value("${app.bootstrap-admin-password:}")
    private String bootstrapAdminPassword;

    @Override
    @Transactional
    public void run(String... args) {
        try {
            initRoles();
            // khoa / phòng do admin quản lý (bộ test: R__Seed_test_data)
            // — chỉ tự tạo danh sách mặc định ở chế độ demo
            if (seedDemoUsers) {
                initDepartments();
                initUsers();
            } else initBootstrapAdmin();
        } catch (Exception e) {
            log.error("Failed to initialize user accounts or roles: {}", e.getMessage(), e);
        }
    }

    private void initRoles() {
        String[][] defaultRoles = {
            {PredefinedRole.ADMIN_ROLE, "System administrator"},
            {PredefinedRole.THU_KY, "Thư ký"},
            {"GIANG_VIEN", "Giảng viên"},
            {PredefinedRole.QUAN_TRI_VIEN_KHOA, "Quản trị viên khoa"},
            // TV_HOI_DONG / TV_HOI_DONG_TRUONG / CHU_TICH_HD_TRUONG:
            // không còn là vai trò tài khoản (2026-11-27)
            {PredefinedRole.QUAN_TRI_VIEN_QLKH_HTQT, "Quản trị viên phòng QLKH & HTQT"}
        };

        for (String[] r : defaultRoles) {
            String roleName = r[0];
            String roleDesc = r[1];
            if (!roleRepository.existsById(roleName)) {
                Role role = Role.builder().name(roleName).description(roleDesc).build();
                roleRepository.save(role);
                log.info("Initialized role: {}", roleName);
            }
        }
    }

    private void initDepartments() {
        String[][] defaultDepartments = {
            {"CNTT", "Khoa Công nghệ thông tin"},
            {"DDT", "Khoa Điện - Điện tử"},
            {"CK", "Khoa Cơ khí"},
            {"QTKD", "Khoa Quản trị kinh doanh"},
            {"TCNH", "Khoa Tài chính - Ngân hàng"},
            {"NN", "Khoa Ngoại ngữ"},
            {"HOA", "Khoa Công nghệ Hóa học"},
            {"BGH", "Ban Giám hiệu"},
            {"PDT", "Phòng Đào tạo"},
            {"TCHC", "Phòng Tổ chức - Hành chính"}
        };

        for (String[] d : defaultDepartments) {
            String code = d[0];
            String name = d[1];
            if (!departmentRepository.existsByDepartmentCode(code)) {
                Department department =
                        Department.builder().departmentCode(code).departmentName(name).build();
                departmentRepository.save(department);
                log.info("Initialized department: {} - {}", code, name);
            }
        }
    }

    private void initBootstrapAdmin() {
        if (bootstrapAdminPassword == null || bootstrapAdminPassword.isBlank()) return;
        createOrUpdateUser(
                "admin",
                bootstrapAdminPassword,
                "Quản Trị Viên Hệ Thống",
                "admin@iuh.edu.vn",
                "",
                departmentRepository.findByDepartmentCode("CNTT").orElse(null),
                getRolesByName(PredefinedRole.ADMIN_ROLE),
                new BCryptPasswordEncoder(10));
    }

    private void initUsers() {
        PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(10);
        Department cnttDept = departmentRepository.findByDepartmentCode("CNTT").orElse(null);

        // tài khoản quản trị chỉ cần ADMIN (ADMIN bao gồm mọi vai trò);
        // không gắn vai trò khoa để khỏi chiếm chỗ QTV khoa
        Set<Role> allRolesSet = getRolesByName(PredefinedRole.ADMIN_ROLE);

        // 1. Super Admin (Full quyền)
        createOrUpdateUser(
                "superadmin",
                "password123",
                "Quản Trị Viên Toàn Quyền (Full Roles)",
                "superadmin@iuh.edu.vn",
                "0900000001",
                cnttDept,
                allRolesSet,
                passwordEncoder);

        // 2. Giảng viên (Giảng viên)
        Set<Role> gvRoles = getRolesByName("GIANG_VIEN");
        createOrUpdateUser(
                "giangvien",
                "password123",
                "TS. Nguyễn Văn Giảng",
                "giangvien@iuh.edu.vn",
                "0900000002",
                cnttDept,
                gvRoles,
                passwordEncoder);

        // 3. Thành viên Hội đồng Khoa
        Set<Role> tvhdRoles = getRolesByName(PredefinedRole.TV_HOI_DONG, "GIANG_VIEN");
        createOrUpdateUser(
                "tv_hoidong",
                "password123",
                "PGS.TS. Trần Thị Hội Đồng",
                "tv_hoidong@iuh.edu.vn",
                "0900000003",
                cnttDept,
                tvhdRoles,
                passwordEncoder);

        // 4. Quản trị viên Khoa & Trưởng Khoa
        Set<Role> qtvKhoaRoles =
                cnttDept != null
                                && userRepository.unitAdminTakenByOther(
                                        cnttDept.getId(), "qtv_khoa")
                        ? getRolesByName(
                                "GIANG_VIEN") // mỗi khoa 1 QTV khoa: khoa đã có người giữ thì tài
                        // khoản mẫu chỉ là giảng viên
                        : getRolesByName(PredefinedRole.QUAN_TRI_VIEN_KHOA, "GIANG_VIEN");
        createOrUpdateUser(
                "qtv_khoa",
                "password123",
                "TS. Lê Quản Trị Khoa",
                "qtv_khoa@iuh.edu.vn",
                "0900000004",
                cnttDept,
                qtvKhoaRoles,
                passwordEncoder);

        // 5. Quản trị viên QLKH & HTQT
        Set<Role> qlkhRoles = getRolesByName(PredefinedRole.QUAN_TRI_VIEN_QLKH_HTQT);
        createOrUpdateUser(
                "qtv_qlkh",
                "password123",
                "ThS. Phạm Khoa Học (QLKH & HTQT)",
                "qtv_qlkh@iuh.edu.vn",
                "0900000005",
                cnttDept,
                qlkhRoles,
                passwordEncoder);

        // 6. Quản trị viên hệ thống (cũng cấp Full quyền)
        createOrUpdateUser(
                "admin",
                "admin",
                "Quản Trị Viên Hệ Thống (Full Roles)",
                "admin@iuh.edu.vn",
                "0900000000",
                cnttDept,
                allRolesSet,
                passwordEncoder);

        // 7. Tạo các nhân vật theo bộ ca kiểm thử thủ công (Bảng 1.1)
        // 00000001 - Quản Trị Viên Hệ Thống
        createOrUpdateUser(
                "00000001",
                "password123",
                "Quản Trị Viên Hệ Thống (Seed)",
                "admin.seed@iuh.edu.vn",
                "0900000010",
                cnttDept,
                allRolesSet,
                passwordEncoder);

        // Không tạo tài khoản 01002001 / 01003001 / 01004001: đó là CÙNG NGƯỜI với qtv_khoa /
        // giangvien / tv_hoidong
        // ở trên (mỗi người chỉ một tài khoản). Tạo thêm sẽ thành 2 tài khoản cùng tên trong Khoa
        // CNTT và danh sách
        // duyệt hồ sơ hiện 2 dòng (dữ liệu cũ đã gộp 2026-11-20).

        // 01003002 - ThS. Trần Thị Giảng 2
        createOrUpdateUser(
                "01003002",
                "password123",
                "ThS. Trần Thị Giảng 2",
                "giangvien2@iuh.edu.vn",
                "0900000013",
                cnttDept,
                gvRoles,
                passwordEncoder);

        // 02001001 - CN. Phạm Hành Chính (Phòng Đào tạo)
        Department pdtDept =
                departmentRepository
                        .findByDepartmentCode("PDT")
                        .orElseGet(
                                () ->
                                        departmentRepository.save(
                                                Department.builder()
                                                        .departmentCode("PDT")
                                                        .departmentName("Phòng Đào tạo")
                                                        .build()));
        Set<Role> userRoles = getRolesByName(PredefinedRole.GIANG_VIEN);
        createOrUpdateUser(
                "02001001",
                "password123",
                "CN. Phạm Hành Chính",
                "chuyenvien@iuh.edu.vn",
                "0900000014",
                pdtDept,
                userRoles,
                passwordEncoder);
    }

    /**
     * Tài khoản hệ thống: không thuộc diện đánh giá viên chức (không kê khai, không tính vào số
     * liệu đơn vị).
     */
    private static final Set<String> SYSTEM_ACCOUNTS = Set.of("admin", "superadmin", "00000001");

    private Set<Role> getRolesByName(String... names) {
        Set<Role> roles = new HashSet<>();
        for (String name : names) {
            roleRepository.findById(name).ifPresent(roles::add);
        }
        return roles;
    }

    private void createOrUpdateUser(
            String personalId,
            String rawPassword,
            String fullName,
            String email,
            String phone,
            Department department,
            Set<Role> roles,
            PasswordEncoder passwordEncoder) {
        var userOpt = userRepository.findByPersonalId(personalId);
        if (userOpt.isEmpty()) {
            User newUser =
                    User.builder()
                            .personalId(personalId)
                            .fullName(fullName)
                            .email(email)
                            .phoneNumber(phone)
                            .password(passwordEncoder.encode(rawPassword))
                            .roles(roles)
                            .department(SYSTEM_ACCOUNTS.contains(personalId) ? null : department)
                            .createdAt(new Date())
                            .updatedAt(new Date())
                            .build();

            userRepository.saveAndFlush(newUser);
            log.info("Created initial account '{}'", personalId);
        } else {
            log.debug(
                    "Initial account '{}' already exists; keeping administrator-managed settings",
                    personalId);
        }
    }
}
