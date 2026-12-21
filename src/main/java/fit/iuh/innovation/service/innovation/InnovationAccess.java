package fit.iuh.innovation.service.innovation;

import fit.iuh.innovation.entity.Innovation;
import fit.iuh.innovation.repository.council.CouncilInnovationRepository;
import fit.iuh.innovation.service.council.CouncilScoringRules;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.*;
import fit.iuh.shared.repository.user.UserRepository;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class InnovationAccess {
    private final UserRepository users;
    private final CouncilInnovationRepository assignments;

    public User viewer() {
        return users.findByPersonalId(
                        SecurityContextHolder.getContext().getAuthentication().getName())
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));
    }

    public void requireRead(Innovation idea) {
        if (!canRead(idea, viewer())) throw new AppException(ErrorCode.UNAUTHORIZED);
    }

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
