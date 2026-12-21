package fit.iuh.innovation.service.form;

import fit.iuh.innovation.dto.request.form.MarkerFieldSchema;
import fit.iuh.innovation.entity.DocumentSignature;
import fit.iuh.innovation.entity.GeneratedDocument;
import fit.iuh.innovation.entity.Innovation;
import fit.iuh.innovation.entity.TemplateVersion;
import fit.iuh.innovation.entity.enums.InnovationStatus;
import fit.iuh.innovation.repository.form.DocumentSignatureRepository;
import fit.iuh.innovation.repository.form.GeneratedDocumentRepository;
import fit.iuh.innovation.repository.innovation.InnovationRepository;
import fit.iuh.innovation.service.form.marker.MarkerDocumentService;
import fit.iuh.innovation.service.innovation.InnovationAccess;
import fit.iuh.notification.Notification;
import fit.iuh.notification.NotificationService;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.repository.user.UserRepository;
import fit.iuh.shared.util.SignatureImages;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/**
 * Trưởng đơn vị (mọi QTV khoa của khoa tác giả) ký xác nhận Mẫu 2 hàng loạt sau khi Khoa duyệt bài
 * (2026-12-15). Ô ký của trưởng đơn vị là ô chữ ký có {@code signer.kind = UNIT_ROLE} hoặc {@code
 * fillStep >= 2}; tác giả không điền ô này. Ký = điền lại văn bản với ảnh chữ ký (chữ ký hồ sơ hoặc
 * vẽ tay), lưu lịch sử ký và báo tác giả.
 */
@Service
@RequiredArgsConstructor
public class UnitSignatureService {
    static final String TYPE = "MAU_2";

    /** Từ khi Khoa duyệt trở đi. */
    static final Set<InnovationStatus> SIGNABLE =
            EnumSet.of(
                    InnovationStatus.KHOA_APPROVED,
                    InnovationStatus.PENDING_TRUONG_REVIEW,
                    InnovationStatus.TRUONG_APPROVED,
                    InnovationStatus.TRUONG_REJECTED,
                    InnovationStatus.FINAL_APPROVED);

    private final GeneratedDocumentRepository documents;
    private final DocumentSignatureRepository signatures;
    private final InnovationRepository innovations;
    private final UserRepository users;
    private final MarkerDocumentService markerDocuments;
    private final NotificationService notifications;
    private final InnovationAccess access;
    private final ObjectMapper mapper;

    /** Một văn bản chờ ký / đã ký của đơn vị. */
    public record Row(
            String documentId,
            String innovationId,
            String innovationName,
            String authorName,
            String departmentName,
            String roundId,
            String roundName,
            String status,
            String signerName,
            Date signedAt) {}

    /** Một lần ký: văn bản, ô chữ ký, người ký, cách ký và thời điểm. */
    public record HistoryItem(
            String documentId,
            String documentName,
            String fieldName,
            String signerName,
            String method,
            Date signedAt) {}

    /** Số văn bản đã ký. */
    public record SignResult(int signed) {}

    /**
     * Văn bản chờ ký (signed=false) hoặc đã ký (signed=true) của khoa người gọi; ADMIN xem mọi
     * khoa.
     */
    @Transactional(readOnly = true)
    public List<Row> list(boolean signed, String roundId, String q) {
        User me = me();
        String dept = admin(me) ? null : departmentId(me);
        if (dept == null && !admin(me)) return List.of();
        var docs =
                documents
                        .findForUnitSigning(TYPE, SIGNABLE, dept, blank(roundId) ? null : roundId)
                        .stream()
                        .filter(d -> !unitFields(d.getTemplateVersion()).isEmpty())
                        .toList();
        if (docs.isEmpty()) return List.of();
        Map<String, DocumentSignature> byDoc = new HashMap<>();
        signatures
                .findByDocumentIds(docs.stream().map(GeneratedDocument::getId).toList())
                .forEach(s -> byDoc.putIfAbsent(s.getDocument().getId(), s));
        return docs.stream()
                .filter(d -> signed == byDoc.containsKey(d.getId()))
                .map(d -> row(d, byDoc.get(d.getId())))
                .filter(r -> matches(q, r.innovationName(), r.authorName()))
                .toList();
    }

    /** Ký nhiều văn bản một lần. signature trống: dùng chữ ký trong hồ sơ của người ký. */
    @Transactional
    @CacheEvict(
            value = {"innovations", "innovation"},
            allEntries = true)
    public SignResult sign(List<String> documentIds, String signature) {
        Set<String> ids = new LinkedHashSet<>(documentIds == null ? List.of() : documentIds);
        ids.removeIf(id -> id == null || id.isBlank());
        if (ids.isEmpty()) throw invalid("Chọn ít nhất một văn bản để ký.");
        if (ids.size() > 200) throw invalid("Mỗi lần ký tối đa 200 văn bản.");
        User me = me();
        DocumentSignature.Method method;
        String image;
        if (signature != null && !signature.isBlank()) {
            SignatureImages.requireValid(signature);
            image = signature;
            method =
                    signature.equals(me.getSignatureUrl())
                            ? DocumentSignature.Method.PROFILE
                            : DocumentSignature.Method.DRAWN;
        } else {
            image = me.getSignatureUrl();
            if (image == null || image.isBlank())
                throw invalid(
                        "Bạn chưa có chữ ký trong hồ sơ. Hãy ký tay hoặc cập nhật chữ ký ở trang cá nhân.");
            method = DocumentSignature.Method.PROFILE;
        }
        Map<String, Boolean> alreadySigned = new HashMap<>();
        signatures
                .findByDocumentIds(ids)
                .forEach(s -> alreadySigned.put(s.getDocument().getId(), true));
        List<NotificationService.Message> messages = new ArrayList<>();
        Date now = new Date();
        for (String id : ids) {
            GeneratedDocument doc =
                    documents
                            .findById(id)
                            .orElseThrow(() -> new AppException(ErrorCode.DOCUMENT_NOT_FOUND));
            Innovation idea = doc.getInnovation();
            String name = idea == null ? id : "“" + idea.getInnovationName() + "”";
            if (idea == null
                    || doc.getFormTemplate() == null
                    || !TYPE.equals(doc.getFormTemplate().getTemplateType()))
                throw invalid(name + ": không phải Mẫu 2 của sáng kiến.");
            if (!admin(me)
                    && !Objects.equals(
                            departmentId(me),
                            idea.getUser() == null ? null : departmentId(idea.getUser())))
                throw new AppException(
                        ErrorCode.UNAUTHORIZED, name + " không thuộc đơn vị của bạn.");
            if (!SIGNABLE.contains(idea.getStatus()))
                throw invalid(name + " chưa được Khoa duyệt.");
            if (alreadySigned.containsKey(id)) throw invalid(name + " đã được ký.");
            var fields = unitFields(doc.getTemplateVersion());
            if (fields.isEmpty()) throw invalid(name + ": mẫu không có ô ký của trưởng đơn vị.");
            Map<String, Object> values = new LinkedHashMap<>();
            fields.forEach(f -> values.put(f.name(), image));
            markerDocuments.refill(doc, values);
            for (var f : fields)
                signatures.save(
                        DocumentSignature.builder()
                                .document(doc)
                                .innovationId(idea.getId())
                                .fieldName(f.name())
                                .signerUserId(me.getId())
                                .signerName(me.getFullName())
                                .method(method)
                                .signedAt(now)
                                .build());
            people(idea)
                    .forEach(
                            userId ->
                                    messages.add(
                                            new NotificationService.Message(
                                                    userId,
                                                    "Mẫu 2 đã được đơn vị ký xác nhận",
                                                    me.getFullName()
                                                            + " đã ký xác nhận Báo cáo mô tả sáng kiến "
                                                            + name
                                                            + ".",
                                                    Notification.Type.DOCUMENT_SIGNED,
                                                    "/innovations/" + idea.getId(),
                                                    "unit-signed:" + doc.getId() + ":" + userId)));
        }
        if (!messages.isEmpty()) notifications.send(messages);
        return new SignResult(ids.size());
    }

    /** Lịch sử ký văn bản của một sáng kiến (cho dòng thời gian trang chi tiết). */
    @Transactional(readOnly = true)
    public List<HistoryItem> history(String innovationId) {
        Innovation idea =
                innovations
                        .findById(innovationId)
                        .orElseThrow(() -> new AppException(ErrorCode.INNOVATION_NOT_FOUND));
        access.requireRead(idea);
        return signatures.findByInnovationIdOrderBySignedAtAsc(innovationId).stream()
                .map(
                        s ->
                                new HistoryItem(
                                        s.getDocument().getId(),
                                        s.getDocument().getFormTemplate() == null
                                                ? null
                                                : s.getDocument().getFormTemplate().getName(),
                                        s.getFieldName(),
                                        s.getSignerName(),
                                        s.getMethod().name(),
                                        s.getSignedAt()))
                .toList();
    }

    /** Ô chữ ký trưởng đơn vị trong phiên bản mẫu. */
    List<MarkerFieldSchema> unitFields(TemplateVersion version) {
        if (version == null || version.getFieldsV2Json() == null) return List.of();
        try {
            return Arrays.stream(
                            mapper.readValue(version.getFieldsV2Json(), MarkerFieldSchema[].class))
                    .filter(UnitSignatureService::isUnitSignature)
                    .toList();
        } catch (RuntimeException unreadable) {
            return List.of();
        }
    }

    /** Ô chữ ký của trưởng đơn vị (người ký theo vai trò đơn vị, hoặc ô điền ở bước 2 trở đi). */
    public static boolean isUnitSignature(MarkerFieldSchema f) {
        return f != null
                && "signature".equals(f.type())
                && ((f.signer() != null && "UNIT_ROLE".equals(f.signer().kind()))
                        || (f.fillStep() != null && f.fillStep() >= 2));
    }

    private static Row row(GeneratedDocument d, DocumentSignature s) {
        Innovation i = d.getInnovation();
        var round = i.getInnovationRound();
        return new Row(
                d.getId(),
                i.getId(),
                i.getInnovationName(),
                i.getUser() == null ? null : i.getUser().getFullName(),
                i.getUser() == null || i.getUser().getDepartment() == null
                        ? null
                        : i.getUser().getDepartment().getDepartmentName(),
                round == null ? null : round.getId(),
                round == null ? null : round.getName(),
                i.getStatus() == null ? null : i.getStatus().name(),
                s == null ? null : s.getSignerName(),
                s == null ? null : s.getSignedAt());
    }

    private static Set<String> people(Innovation i) {
        Set<String> people = new LinkedHashSet<>();
        if (i.getUser() != null) people.add(i.getUser().getId());
        if (i.getCoInnovation() != null)
            i.getCoInnovation()
                    .forEach(
                            c -> {
                                if (c.getUser() != null) people.add(c.getUser().getId());
                            });
        return people;
    }

    private User me() {
        String personalId = SecurityContextHolder.getContext().getAuthentication().getName();
        return users.findByPersonalId(personalId)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));
    }

    private static boolean admin(User u) {
        return u.getRoles() != null
                && u.getRoles().stream().anyMatch(r -> "ADMIN".equals(r.getName()));
    }

    private static String departmentId(User u) {
        return u == null || u.getDepartment() == null ? null : u.getDepartment().getId();
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }

    private static boolean matches(String q, String... values) {
        if (blank(q)) return true;
        String needle = q.strip().toLowerCase(Locale.ROOT);
        for (String v : values)
            if (v != null && v.toLowerCase(Locale.ROOT).contains(needle)) return true;
        return false;
    }

    private static AppException invalid(String message) {
        return new AppException(ErrorCode.INVALID_REQUEST, message);
    }
}
