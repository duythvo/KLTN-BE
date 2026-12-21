package fit.iuh.innovation.service.innovation;

import fit.iuh.innovation.entity.Innovation;
import fit.iuh.innovation.entity.enums.InnovationRoundStatus;
import fit.iuh.innovation.entity.enums.InnovationStatus;
import fit.iuh.innovation.repository.innovation.InnovationRepository;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.repository.user.UserRepository;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sáng kiến không chấm điểm (2026-12-15): QTV khoa duyệt / không duyệt thẳng, không qua hội đồng.
 * Duyệt → "Khoa duyệt": ký Mẫu 2 như bài thường, bỏ qua Hội đồng Trường, vào danh sách chờ công bố
 * của QLKH.
 */
@Service
@RequiredArgsConstructor
public class FacultyDecisionService {
    private final InnovationRepository innovations;
    private final UserRepository users;

    /** Số sáng kiến đã được quyết định. */
    public record Result(int decided) {}

    @Transactional
    @CacheEvict(
            value = {"innovations", "innovation"},
            allEntries = true)
    /**
     * Quản trị khoa duyệt / không duyệt hàng loạt sáng kiến không chấm điểm của khoa mình (Admin
     * được mọi khoa).
     */
    public Result decide(List<String> innovationIds, boolean approve) {
        Set<String> ids = new LinkedHashSet<>(innovationIds == null ? List.of() : innovationIds);
        ids.removeIf(id -> id == null || id.isBlank());
        if (ids.isEmpty()) throw invalid("Chọn ít nhất một sáng kiến.");
        User me = me();
        boolean admin =
                me.getRoles() != null
                        && me.getRoles().stream().anyMatch(r -> "ADMIN".equals(r.getName()));
        String myDept = me.getDepartment() == null ? null : me.getDepartment().getId();
        List<Innovation> picked = innovations.findAllById(ids);
        if (picked.size() != ids.size()) throw invalid("Có sáng kiến không tồn tại.");
        Date now = new Date();
        for (Innovation i : picked) {
            String name = "“" + i.getInnovationName() + "”";
            String dept =
                    i.getUser() == null || i.getUser().getDepartment() == null
                            ? null
                            : i.getUser().getDepartment().getId();
            if (!admin && (myDept == null || !myDept.equals(dept)))
                throw new AppException(ErrorCode.UNAUTHORIZED, name + " không thuộc khoa của bạn.");
            if (i.isScore())
                throw invalid(
                        name + " là sáng kiến có chấm điểm — kết quả do hội đồng khoa quyết định.");
            if (i.getStatus() != InnovationStatus.SUBMITTED)
                throw invalid(name + " chưa nộp hoặc đã có kết luận của Khoa.");
            if (i.getInnovationRound() == null
                    || i.getInnovationRound().getInnovationRoundStatus()
                            != InnovationRoundStatus.ACTIVE)
                throw invalid(name + " thuộc đợt không còn hoạt động.");
            i.setStatus(approve ? InnovationStatus.KHOA_APPROVED : InnovationStatus.KHOA_REJECTED);
            i.setKhoaDecidedAt(now);
            i.setKhoaDecidedBy(me.getFullName());
        }
        innovations.saveAll(picked);
        return new Result(picked.size());
    }

    private User me() {
        String personalId = SecurityContextHolder.getContext().getAuthentication().getName();
        return users.findByPersonalId(personalId)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));
    }

    private static AppException invalid(String message) {
        return new AppException(ErrorCode.INVALID_REQUEST, message);
    }
}
