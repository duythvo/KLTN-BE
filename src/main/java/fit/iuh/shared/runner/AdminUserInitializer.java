package fit.iuh.shared.runner;

import fit.iuh.shared.constant.PredefinedRole;
import fit.iuh.shared.entity.Department;
import fit.iuh.shared.entity.Role;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.repository.department.DepartmentRepository;
import fit.iuh.shared.repository.user.RoleRepository;
import fit.iuh.shared.repository.user.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/**
 * Runner to ensure that all standard roles, default departments, and demo user accounts exist upon startup.
 */
@Component
@Order(1)
@RequiredArgsConstructor
@Slf4j
public class AdminUserInitializer implements CommandLineRunner {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final DepartmentRepository departmentRepository;

    @Override
    @Transactional
    public void run(String... args) {
        try {
            initRoles();
            initDepartments();
            initUsers();
        } catch (Exception e) {
            log.error("Failed to initialize user accounts or roles: {}", e.getMessage(), e);
        }
    }

    private void initRoles() {
        String[][] defaultRoles = {
                {PredefinedRole.ADMIN_ROLE, "System administrator"},
                {PredefinedRole.QUAN_TRI_VIEN_HE_THONG, "Quản trị viên hệ thống"},
                {PredefinedRole.USER_ROLE, "Default user"},
                {"GIANG_VIEN", "Giảng viên"},
                {PredefinedRole.QUAN_TRI_VIEN_KHOA, "Quản trị viên khoa"},
                {PredefinedRole.TRUONG_KHOA, "Trưởng khoa"},
                {PredefinedRole.TV_HOI_DONG, "Thành viên hội đồng khoa"},
                {PredefinedRole.THU_KY, "Thư ký hội đồng"},
                {PredefinedRole.QUAN_TRI_VIEN_QLKH_HTQT, "Quản trị viên phòng QLKH & HTQT"},
                {PredefinedRole.TV_HOI_DONG_TRUONG, "Thành viên hội đồng trường"},
                {PredefinedRole.CHU_TICH_HD_TRUONG, "Chủ tịch hội đồng trường"}
        };

        for (String[] r : defaultRoles) {
            String roleName = r[0];
            String roleDesc = r[1];
            if (!roleRepository.existsById(roleName)) {
                Role role = Role.builder()
                        .name(roleName)
                        .description(roleDesc)
                        .build();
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
                {"HOA", "Khoa Công nghệ Hóa học"}
        };

        for (String[] d : defaultDepartments) {
            String code = d[0];
            String name = d[1];
            if (!departmentRepository.existsByDepartmentCode(code)) {
                Department department = Department.builder()
                        .departmentCode(code)
                        .departmentName(name)
                        .build();
                departmentRepository.save(department);
                log.info("Initialized department: {} - {}", code, name);
            }
        }
    }

    private void initUsers() {
        PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(10);
        Department cnttDept = departmentRepository.findByDepartmentCode("CNTT").orElse(null);

        // Fetch all roles for superadmin
        List<Role> allRoles = roleRepository.findAll();
        Set<Role> allRolesSet = new HashSet<>(allRoles);

        // 1. Super Admin (Full quyền)
        createOrUpdateUser(
                "superadmin",
                "password123",
                "Quản Trị Viên Toàn Quyền (Full Roles)",
                "superadmin@iuh.edu.vn",
                "0900000001",
                cnttDept,
                allRolesSet,
                passwordEncoder
        );

        // 2. Giảng viên (Giảng viên)
        Set<Role> gvRoles = getRolesByName("GIANG_VIEN", PredefinedRole.USER_ROLE);
        createOrUpdateUser(
                "giangvien",
                "password123",
                "TS. Nguyễn Văn Giảng",
                "giangvien@iuh.edu.vn",
                "0900000002",
                cnttDept,
                gvRoles,
                passwordEncoder
        );

        // 3. Thành viên Hội đồng Khoa
        Set<Role> tvhdRoles = getRolesByName(PredefinedRole.TV_HOI_DONG, "GIANG_VIEN", PredefinedRole.USER_ROLE);
        createOrUpdateUser(
                "tv_hoidong",
                "password123",
                "PGS.TS. Trần Thị Hội Đồng",
                "tv_hoidong@iuh.edu.vn",
                "0900000003",
                cnttDept,
                tvhdRoles,
                passwordEncoder
        );

        // 4. Quản trị viên Khoa & Trưởng Khoa
        Set<Role> qtvKhoaRoles = getRolesByName(PredefinedRole.QUAN_TRI_VIEN_KHOA, PredefinedRole.TRUONG_KHOA, "GIANG_VIEN", PredefinedRole.USER_ROLE);
        createOrUpdateUser(
                "qtv_khoa",
                "password123",
                "TS. Lê Quản Trị Khoa",
                "qtv_khoa@iuh.edu.vn",
                "0900000004",
                cnttDept,
                qtvKhoaRoles,
                passwordEncoder
        );

        // 5. Quản trị viên QLKH & HTQT
        Set<Role> qlkhRoles = getRolesByName(PredefinedRole.QUAN_TRI_VIEN_QLKH_HTQT, PredefinedRole.USER_ROLE);
        createOrUpdateUser(
                "qtv_qlkh",
                "password123",
                "ThS. Phạm Khoa Học (QLKH & HTQT)",
                "qtv_qlkh@iuh.edu.vn",
                "0900000005",
                cnttDept,
                qlkhRoles,
                passwordEncoder
        );

        // 6. Quản trị viên hệ thống (cũng cấp Full quyền)
        createOrUpdateUser(
                "admin",
                "admin",
                "Quản Trị Viên Hệ Thống (Full Roles)",
                "admin@iuh.edu.vn",
                "0900000000",
                cnttDept,
                allRolesSet,
                passwordEncoder
        );

        // 7. Seed Personas from Manual Test Cases (Table 1.1)
        // 00000001 - Quản Trị Viên Hệ Thống
        createOrUpdateUser(
                "00000001",
                "password123",
                "Quản Trị Viên Hệ Thống (Seed)",
                "admin.seed@iuh.edu.vn",
                "0900000010",
                cnttDept,
                allRolesSet,
                passwordEncoder
        );

        // 01002001 - TS. Lê Quản Trị Khoa
        createOrUpdateUser(
                "01002001",
                "password123",
                "TS. Lê Quản Trị Khoa",
                "qtv_khoa.seed@iuh.edu.vn",
                "0900000011",
                cnttDept,
                qtvKhoaRoles,
                passwordEncoder
        );

        // 01003001 - TS. Nguyễn Văn Giảng
        createOrUpdateUser(
                "01003001",
                "password123",
                "TS. Nguyễn Văn Giảng",
                "giangvien.seed@iuh.edu.vn",
                "0900000012",
                cnttDept,
                gvRoles,
                passwordEncoder
        );

        // 01003002 - ThS. Trần Thị Giảng 2
        createOrUpdateUser(
                "01003002",
                "password123",
                "ThS. Trần Thị Giảng 2",
                "giangvien2@iuh.edu.vn",
                "0900000013",
                cnttDept,
                gvRoles,
                passwordEncoder
        );

        // 02001001 - CN. Phạm Hành Chính (Phòng Đào tạo)
        Department pdtDept = departmentRepository.findByDepartmentCode("PDT")
                .orElseGet(() -> departmentRepository.save(Department.builder()
                        .departmentCode("PDT")
                        .departmentName("Phòng Đào tạo")
                        .build()));
        Set<Role> userRoles = getRolesByName(PredefinedRole.USER_ROLE);
        createOrUpdateUser(
                "02001001",
                "password123",
                "CN. Phạm Hành Chính",
                "chuyenvien@iuh.edu.vn",
                "0900000014",
                pdtDept,
                userRoles,
                passwordEncoder
        );

        // 01004001 - PGS.TS. Trần Thị Hội Đồng
        createOrUpdateUser(
                "01004001",
                "password123",
                "PGS.TS. Trần Thị Hội Đồng",
                "tv_hoidong.seed@iuh.edu.vn",
                "0900000015",
                cnttDept,
                tvhdRoles,
                passwordEncoder
        );
    }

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
            PasswordEncoder passwordEncoder
    ) {
        var userOpt = userRepository.findByPersonalId(personalId);
        if (userOpt.isEmpty()) {
            User newUser = User.builder()
                    .personalId(personalId)
                    .fullName(fullName)
                    .email(email)
                    .phoneNumber(phone)
                    .password(passwordEncoder.encode(rawPassword))
                    .roles(roles)
                    .department(department)
                    .createdAt(new Date())
                    .updatedAt(new Date())
                    .build();

            userRepository.saveAndFlush(newUser);
            log.info(">>> [AdminUserInitializer] Created account: username='{}', password='{}', roles={}", personalId, rawPassword, roles.stream().map(Role::getName).toList());
            System.out.println(">>> [AdminUserInitializer] Created account: " + personalId + " / " + rawPassword);
        } else {
            User existing = userOpt.get();
            boolean needsUpdate = false;

            // Ensure password matches
            if (!passwordEncoder.matches(rawPassword, existing.getPassword())) {
                existing.setPassword(passwordEncoder.encode(rawPassword));
                needsUpdate = true;
            }

            // Ensure roles
            if (existing.getRoles() == null) {
                existing.setRoles(new HashSet<>(roles));
                needsUpdate = true;
            } else {
                for (Role r : roles) {
                    if (existing.getRoles().stream().noneMatch(x -> x.getName().equals(r.getName()))) {
                        existing.getRoles().add(r);
                        needsUpdate = true;
                    }
                }
            }

            // Ensure department
            if (existing.getDepartment() == null && department != null) {
                existing.setDepartment(department);
                needsUpdate = true;
            }

            if (needsUpdate) {
                existing.setUpdatedAt(new Date());
                userRepository.saveAndFlush(existing);
                log.info(">>> [AdminUserInitializer] Updated account '{}' with latest roles/credentials.", personalId);
                System.out.println(">>> [AdminUserInitializer] Updated account: " + personalId);
            } else {
                System.out.println(">>> [AdminUserInitializer] Account already up-to-date: " + personalId);
            }
        }
    }
}
