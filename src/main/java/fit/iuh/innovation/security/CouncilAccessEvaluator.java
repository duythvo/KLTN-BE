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
 * <p>Vì thành viên hội đồng không bắt buộc có global role TV_HOI_DONG..., quyền đọc/chấm của họ
 * phải đến từ bản ghi council_member chứ không từ user.roles. Quyền ghi/quản lý hội đồng: global
 * role (QLKH, QTV khoa, ADMIN) hoặc là Chủ tịch của chính hội đồng đó khi hội đồng còn hiệu lực
 * (2026-11-27: bỏ vai trò tài khoản TV_HOI_DONG / TV_HOI_DONG_TRUONG / CHU_TICH_HD_TRUONG — tư cách
 * thành viên là tạm thời theo hội đồng).
 */
@Component("councilAccess")
@RequiredArgsConstructor
public class CouncilAccessEvaluator {
    private final CouncilMemberRepository councilMemberRepository;

    /** Người đang đăng nhập có phải thành viên của hội đồng {@code councilId}. */
    public boolean isMember(String councilId) {
        String personalId = currentPersonalId();
        return personalId != null
                && councilId != null
                && councilMemberRepository.existsByCouncil_IdAndUser_PersonalId(
                        councilId, personalId);
    }

    /**
     * Người đang đăng nhập là Chủ tịch của hội đồng {@code councilId} và hội đồng chưa kết thúc.
     */
    public boolean isChair(String councilId) {
        String personalId = currentPersonalId();
        return personalId != null
                && councilId != null
                && councilMemberRepository.isActiveChair(councilId, personalId);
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
