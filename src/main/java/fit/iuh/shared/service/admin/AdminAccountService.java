package fit.iuh.shared.service.admin;

import fit.iuh.shared.dto.response.auth.UserResponse;
import fit.iuh.innovation.entity.AdminAuditEvent;
import fit.iuh.shared.exception.*;
import fit.iuh.shared.mapper.user.UserMapper;
import fit.iuh.innovation.repository.AdminAuditRepository;
import fit.iuh.shared.repository.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

public interface AdminAccountService {
    UserResponse setActive(String id, boolean active);
    void resetPassword(String id, String password);
}
