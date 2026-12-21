package fit.iuh.shared.service.admin.impl;

import fit.iuh.innovation.entity.AdminAuditEvent;
import fit.iuh.innovation.repository.AdminAuditRepository;
import fit.iuh.shared.dto.response.auth.UserResponse;
import fit.iuh.shared.exception.*;
import fit.iuh.shared.mapper.user.UserMapper;
import fit.iuh.shared.repository.user.UserRepository;
import fit.iuh.shared.service.admin.AdminAccountService;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Cài đặt {@link AdminAccountService}. */
@Service
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN')")
public class AdminAccountServiceImpl implements AdminAccountService {
    private final UserRepository users;
    private final UserMapper mapper;
    private final PasswordEncoder encoder;
    private final AdminAuditRepository audit;

    @Transactional
    @CacheEvict(
            value = {"user", "users"},
            allEntries = true)
    public UserResponse setActive(String id, boolean active) {
        var user =
                users.findById(id).orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));
        String actor = SecurityContextHolder.getContext().getAuthentication().getName();
        if (!active && user.getPersonalId().equals(actor))
            throw new AppException(ErrorCode.ADMIN_SELF_MODIFICATION);
        user.setDisabled(!active);
        user.setTokenVersion(user.getTokenVersion() + 1);
        audit.save(new AdminAuditEvent(actor, active ? "ACCOUNT_ENABLED" : "ACCOUNT_DISABLED", id));
        return mapper.toUserResponse(users.save(user));
    }

    @Transactional
    @CacheEvict(
            value = {"user", "users"},
            allEntries = true)
    public void resetPassword(String id, String password) {
        var user =
                users.findById(id).orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));
        user.setPassword(encoder.encode(password));
        user.setTokenVersion(user.getTokenVersion() + 1);
        users.save(user);
        audit.save(
                new AdminAuditEvent(
                        SecurityContextHolder.getContext().getAuthentication().getName(),
                        "PASSWORD_RESET",
                        id));
    }
}
