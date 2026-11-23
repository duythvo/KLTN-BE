package fit.iuh.evaluation.service;

import fit.iuh.evaluation.entity.PartyCell;
import fit.iuh.evaluation.repository.PartyCellRepository;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.repository.user.RoleRepository;
import fit.iuh.shared.repository.user.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.Objects;

/**
 * Giữ vai trò BI_THU_CHI_BO khớp với bí thư đã chọn ở chi bộ (quyết định 2026-11-23, cách 2): chọn bí thư → tự cấp vai trò;
 * đổi bí thư → tự gỡ khỏi người cũ nếu không còn là bí thư chi bộ nào. Vai trò này quyết định Bí thư không kê khai.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PartySecretaryRoleSync {

    private final PartyCellRepository partyCells;
    private final UserRepository users;
    private final RoleRepository roles;

    /** Sau khi lưu chi bộ: cấp cho bí thư mới, gỡ khỏi bí thư cũ (nếu khác và không còn làm bí thư chi bộ khác). */
    @Transactional
    public void afterSecretaryChange(String oldSecretaryId, String newSecretaryId) {
        if (newSecretaryId != null) grant(newSecretaryId);
        if (oldSecretaryId != null && !Objects.equals(oldSecretaryId, newSecretaryId) && partyCells.findBySecretaryId(oldSecretaryId).isEmpty())
            revoke(oldSecretaryId);
    }

    /** Một lần lúc khởi động: bí thư đã gán trước đây mà chưa có vai trò thì cấp (không gỡ ai). */
    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void syncExisting() {
        partyCells.findAll().stream().map(PartyCell::getSecretaryId).filter(Objects::nonNull).distinct().forEach(this::grant);
    }

    private void grant(String userId) {
        var role = roles.findById(User.PARTY_SECRETARY_ROLE).orElse(null);
        User u = users.findById(userId).orElse(null);
        if (role == null || u == null) return;
        var set = u.getRoles() == null ? new HashSet<fit.iuh.shared.entity.Role>() : new HashSet<>(u.getRoles());
        if (set.stream().anyMatch(r -> User.PARTY_SECRETARY_ROLE.equals(r.getName()))) return;
        set.add(role);
        u.setRoles(set);
        users.save(u);
        log.info("Cấp vai trò {} cho bí thư chi bộ {}", User.PARTY_SECRETARY_ROLE, u.getPersonalId());
    }

    private void revoke(String userId) {
        User u = users.findById(userId).orElse(null);
        if (u == null || u.getRoles() == null) return;
        var set = new HashSet<>(u.getRoles());
        if (set.removeIf(r -> User.PARTY_SECRETARY_ROLE.equals(r.getName()))) {
            u.setRoles(set);
            users.save(u);
            log.info("Gỡ vai trò {} khỏi {} (không còn là bí thư chi bộ)", User.PARTY_SECRETARY_ROLE, u.getPersonalId());
        }
    }
}
