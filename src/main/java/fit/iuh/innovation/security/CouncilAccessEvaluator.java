package fit.iuh.innovation.security;

import fit.iuh.innovation.repository.council.CouncilMemberRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Phân quyền theo NGỮ CẢNH phân công hội đồng, dùng trong SpEL của @PreAuthorize:
 * {@code @councilAccess.isMember(#councilId)}.
 *
 * <p>Vì thành viên hội đồng không bắt buộc có global role TV_HOI_DONG..., quyền đọc/chấm
 * của họ phải đến từ bản ghi council_member chứ không từ user.roles.
 * Quyền ghi/quản lý hội đồng KHÔNG đi qua đây — vẫn giữ global role.
 */
@Component("councilAccess")
@RequiredArgsConstructor
public class CouncilAccessEvaluator {
    private final CouncilMemberRepository councilMemberRepository;

    /** Người đang đăng nhập có phải thành viên của hội đồng {@code councilId}. */
    public boolean isMember(String councilId) {
        String personalId = currentPersonalId();
        return personalId != null && councilId != null
                && councilMemberRepository.existsByCouncil_IdAndUser_PersonalId(councilId, personalId);
    }

    /** Người đang đăng nhập có thuộc ít nhất một hội đồng (dùng cho "Hội đồng của tôi"). */
    public boolean hasAnyMembership() {
        String personalId = currentPersonalId();
        return personalId != null && councilMemberRepository.existsByUser_PersonalId(personalId);
    }

    private String currentPersonalId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.isAuthenticated() ? auth.getName() : null;
    }
}
