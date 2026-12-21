package fit.iuh.innovation.service.innovation.support;

import fit.iuh.innovation.entity.Innovation;
import fit.iuh.innovation.repository.council.CouncilInnovationRepository;
import fit.iuh.innovation.service.council.support.CouncilScoringRules;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.*;
import fit.iuh.shared.repository.user.UserRepository;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Kiểm tra quyền xem một sáng kiến.
 *
 * <p>Được xem: Admin / Phòng QLKH, tác giả và đồng tác giả, quản trị viên khoa của khoa tác giả, và
 * thành viên các hội đồng được phân công sáng kiến.
 */
@Component
@RequiredArgsConstructor
public class InnovationAccess {
    private final UserRepository users;
    private final CouncilInnovationRepository assignments;

    /** Người dùng đang đăng nhập. */
    public User viewer() {
        return users.findByPersonalId(
                        SecurityContextHolder.getContext().getAuthentication().getName())
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));
    }

    /**
     * Chặn khi người đang đăng nhập không được xem sáng kiến.
     *
     * @throws AppException {@code UNAUTHORIZED}
     */
    public void requireRead(Innovation idea) {
        if (!canRead(idea, viewer())) throw new AppException(ErrorCode.UNAUTHORIZED);
    }

    /** {@code user} có được xem {@code idea} không (quy tắc ở mô tả lớp). */
    public boolean canRead(Innovation idea, User user) {
        var roles =
                user.getRoles().stream()
                        .map(r -> r.getName())
                        .collect(java.util.stream.Collectors.toSet());
        if (roles.stream().anyMatch(Set.of("ADMIN", "QUAN_TRI_VIEN_QLKH_HTQT")::contains)
                || CouncilScoringRules.isAuthor(idea, user)) return true;
        if (roles.stream().anyMatch(Set.of("QUAN_TRI_VIEN_KHOA")::contains)
                && user.getDepartment() != null
                && idea.getUser() != null
                && idea.getUser().getDepartment() != null
                && user.getDepartment().getId().equals(idea.getUser().getDepartment().getId()))
            return true;
        return assignments.hasReader(idea.getId(), user.getId());
    }
}
