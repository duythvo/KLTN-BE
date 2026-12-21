package fit.iuh.innovation.service.form;

import fit.iuh.innovation.dto.request.form.SourceContext;
import fit.iuh.innovation.entity.GeneratedDocument;
import fit.iuh.innovation.repository.form.GeneratedDocumentRepository;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.repository.department.DepartmentRepository;
import fit.iuh.shared.repository.user.UserRepository;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/**
 * Mẫu 3 — biên bản họp đơn vị đánh giá sáng kiến. Khoa (Quản trị viên khoa) lập cho sáng kiến của
 * khoa mình, Phòng QLKH lập / xem cho mọi khoa. File lập xong được lưu lại để mở lại, xem PDF hoặc
 * tải về.
 */
@Service
@RequiredArgsConstructor
public class UnitMinutesService {
    public static final String TYPE = "MAU_3";
    private static final Set<String> GLOBAL = Set.of("ADMIN", "QUAN_TRI_VIEN_QLKH_HTQT");
    private static final String FACULTY = "QUAN_TRI_VIEN_KHOA";

    private final FormTemplateService templates;
    private final GeneratedDocumentRepository documents;
    private final UserRepository users;
    private final DepartmentRepository departments;
    private final ObjectMapper json;

    /** Một biên bản Mẫu 3 đã lập. */
    public record View(
            String id,
            String templateId,
            String roundId,
            String roundName,
            String departmentName,
            int innovationCount,
            String generatedBy,
            Date createdAt,
            String fileName) {}

    /** Mẫu 3 của đợt (chưa có thì lấy từ thư viện vào đợt). */
    @Transactional
    public String template(String roundId) {
        if (roundId == null || roundId.isBlank())
            throw new AppException(ErrorCode.INVALID_REQUEST, "Chọn đợt sáng kiến.");
        return templates.announcementTemplate(roundId, TYPE);
    }

    /** Các biên bản Mẫu 3 người đang đăng nhập được xem (lọc theo đợt nếu có). */
    @Transactional(readOnly = true)
    public List<View> list(String roundId) {
        User actor = actor();
        Map<String, String> names = new HashMap<>();
        return documents
                .findByTemplateType(TYPE, roundId == null || roundId.isBlank() ? null : roundId)
                .stream()
                .filter(d -> canRead(actor, d))
                .map(
                        d -> {
                            SourceContext ctx = context(d);
                            String dept =
                                    ctx == null || ctx.departmentId() == null
                                            ? null
                                            : departments
                                                    .findById(ctx.departmentId())
                                                    .map(x -> x.getDepartmentName())
                                                    .orElse(null);
                            String by =
                                    d.getGeneratedBy() == null
                                            ? null
                                            : names.computeIfAbsent(
                                                    d.getGeneratedBy(),
                                                    id ->
                                                            users.findByPersonalId(id)
                                                                    .map(User::getFullName)
                                                                    .orElse(id));
                            var round = d.getFormTemplate().getInnovationRound();
                            return new View(
                                    d.getId(),
                                    d.getFormTemplate().getId(),
                                    round == null ? null : round.getId(),
                                    round == null ? null : round.getName(),
                                    dept,
                                    count(ctx),
                                    by,
                                    d.getCreatedAt(),
                                    d.getGeneratedFileName());
                        })
                .toList();
    }

    /**
     * Quyền đọc file Mẫu 3: người lập, Phòng QLKH / Admin, hoặc Quản trị viên khoa cùng khoa với
     * biên bản.
     */
    @Transactional(readOnly = true)
    public boolean canRead(GeneratedDocument doc) {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) return false;
        return users.findByPersonalId(auth.getName()).map(u -> canRead(u, doc)).orElse(false);
    }

    private boolean canRead(User actor, GeneratedDocument doc) {
        if (doc.getFormTemplate() == null || !TYPE.equals(doc.getFormTemplate().getTemplateType()))
            return false;
        if (Objects.equals(doc.getGeneratedBy(), actor.getPersonalId()) || role(actor, GLOBAL))
            return true;
        if (!role(actor, Set.of(FACULTY)) || actor.getDepartment() == null) return false;
        SourceContext ctx = context(doc);
        return ctx != null && Objects.equals(ctx.departmentId(), actor.getDepartment().getId());
    }

    private SourceContext context(GeneratedDocument doc) {
        if (doc.getSourceContextJson() == null) return null;
        try {
            return json.readValue(doc.getSourceContextJson(), SourceContext.class);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static int count(SourceContext ctx) {
        if (ctx == null) return 0;
        if (ctx.innovationIds() != null && !ctx.innovationIds().isEmpty())
            return (int) ctx.innovationIds().stream().distinct().count();
        return ctx.rowBindings() == null
                ? 0
                : ctx.rowBindings().values().stream().mapToInt(List::size).max().orElse(0);
    }

    private static boolean role(User user, Set<String> names) {
        return user.getRoles() != null
                && user.getRoles().stream().anyMatch(r -> names.contains(r.getName()));
    }

    private User actor() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) throw new AppException(ErrorCode.UNAUTHORIZED);
        return users.findByPersonalId(auth.getName())
                .orElseThrow(() -> new AppException(ErrorCode.UNAUTHORIZED));
    }
}
