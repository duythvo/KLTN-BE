package fit.iuh.runner;

import fit.iuh.constant.PredefinedRole;
import fit.iuh.entity.Role;
import fit.iuh.entity.User;
import fit.iuh.repository.user.RoleRepository;
import fit.iuh.repository.user.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Date;
import java.util.HashSet;
import java.util.Set;

/**
 * Runner to ensure that the admin user and system roles exist upon startup.
 * Especially useful when migrating to a new database region.
 */
@Component
@Order(1)
@RequiredArgsConstructor
@Slf4j
public class AdminUserInitializer implements CommandLineRunner {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;

    @Override
    @Transactional
    public void run(String... args) {
        try {
            initRoles();
            initAdminUser();
        } catch (Exception e) {
            log.error("Failed to initialize admin user or roles: {}", e.getMessage(), e);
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

    private void initAdminUser() {
        PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(10);
        String adminPersonalId = "admin";

        var adminOpt = userRepository.findByPersonalId(adminPersonalId);
        if (adminOpt.isEmpty()) {
            Role adminRole = roleRepository.findById(PredefinedRole.ADMIN_ROLE).orElse(null);
            Role sysAdminRole = roleRepository.findById(PredefinedRole.QUAN_TRI_VIEN_HE_THONG).orElse(null);

            Set<Role> roles = new HashSet<>();
            if (adminRole != null) roles.add(adminRole);
            if (sysAdminRole != null) roles.add(sysAdminRole);

            User admin = User.builder()
                    .personalId(adminPersonalId)
                    .fullName("Administrator")
                    .email("admin@iuh.edu.vn")
                    .phoneNumber("0900000000")
                    .password(passwordEncoder.encode("admin"))
                    .roles(roles)
                    .createdAt(new Date())
                    .updatedAt(new Date())
                    .build();

            userRepository.save(admin);
            log.info(">>> [AdminUserInitializer] Successfully created admin account (username: '{}', password: 'admin')", adminPersonalId);
        } else {
            User existingAdmin = adminOpt.get();
            boolean needsUpdate = false;

            // Ensure password matches "admin"
            if (!passwordEncoder.matches("admin", existingAdmin.getPassword())) {
                existingAdmin.setPassword(passwordEncoder.encode("admin"));
                needsUpdate = true;
                log.info(">>> [AdminUserInitializer] Updated admin password to 'admin'");
            }

            // Ensure roles QUAN_TRI_VIEN_HE_THONG and ADMIN are present
            if (existingAdmin.getRoles() == null) {
                existingAdmin.setRoles(new HashSet<>());
            }
            boolean hasSysAdmin = existingAdmin.getRoles().stream().anyMatch(r -> PredefinedRole.QUAN_TRI_VIEN_HE_THONG.equals(r.getName()));
            if (!hasSysAdmin) {
                roleRepository.findById(PredefinedRole.QUAN_TRI_VIEN_HE_THONG).ifPresent(existingAdmin.getRoles()::add);
                roleRepository.findById(PredefinedRole.ADMIN_ROLE).ifPresent(existingAdmin.getRoles()::add);
                needsUpdate = true;
            }

            if (needsUpdate) {
                userRepository.save(existingAdmin);
            }
            log.info(">>> [AdminUserInitializer] Admin account (username: '{}') is ready and verified.", adminPersonalId);
        }
    }
}
