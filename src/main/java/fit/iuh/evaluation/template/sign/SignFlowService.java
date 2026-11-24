package fit.iuh.evaluation.template.sign;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import fit.iuh.evaluation.event.NotifyEvent;
import fit.iuh.evaluation.policy.EvaluationAccessPolicy;
import fit.iuh.evaluation.repository.EmulationDossierRepository;
import fit.iuh.evaluation.repository.PartyCellRepository;
import fit.iuh.innovation.dto.request.form.MarkerFieldSchema;
import fit.iuh.innovation.dto.request.form.SourceContext;
import fit.iuh.innovation.entity.TemplateVersion;
import fit.iuh.innovation.repository.form.TemplateVersionRepository;
import fit.iuh.innovation.service.form.TemplateModuleAccess;
import fit.iuh.innovation.service.form.marker.MarkerDocumentService;
import fit.iuh.innovation.service.form.marker.MarkerValueValidator;
import fit.iuh.innovation.service.form.marker.TemplateSourceResolver;
import fit.iuh.shared.entity.Department;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.exception.MarkerTemplateValidationException;
import fit.iuh.shared.repository.department.DepartmentRepository;
import fit.iuh.shared.repository.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Luồng ký nhiều bước của biểu mẫu EES. Mẫu khai báo trên mỗi ô chữ ký: ai ký (signer.kind / role) và bước thứ mấy
 * (cùng bước = ký song song). Người lập gửi → bước nhỏ nhất tới lượt → ký hết bước thì sang bước sau → xong là HOÀN TẤT.
 * Người ký trả lại (kèm lý do) thì văn bản về người lập; người lập sửa và gửi lại thành văn bản mới.
 * Ô ký đã có chữ ký từ quy trình (trang gửi kèm) thì bước đó tự hoàn tất.
 */
@Service
@RequiredArgsConstructor
public class SignFlowService {
    static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");
    static final Set<String> HEAD_ROLES = Set.of("TRUONG_KHOA", "TRUONG_DON_VI");
    static final ObjectMapper JSON = new ObjectMapper();

    private final SignRequestRepository requests;
    private final TemplateVersionRepository versions;
    private final TemplateSourceResolver resolver;
    private final MarkerDocumentService documents;
    private final MarkerValueValidator validator;
    private final EvaluationAccessPolicy access;
    private final UserRepository users;
    private final DepartmentRepository departments;
    private final EmulationDossierRepository dossiers;
    private final PartyCellRepository partyCells;
    private final ApplicationEventPublisher events;

    public record Candidate(String id, String name, String departmentName) {}
    public record PlanStep(int step, String fieldName, String fieldLabel, String signerKind, String role, boolean preSigned, List<Candidate> candidates) {}
    public record PlanRequest(String templateId, Map<String, Object> values, SourceContext context) {}
    /** picks: fieldName → userId cho ô "người gửi chọn" hoặc ô có nhiều người phù hợp. */
    public record CreateRequest(String templateId, String title, Map<String, Object> values, SourceContext context, Map<String, String> picks) {}
    public record StepView(String id, int step, String fieldName, String fieldLabel, String signerKind, String role, String assigneeId,
                           String assigneeName, String status, String signerName, Instant signedAt) {}
    public record RequestView(String id, String title, String templateId, String templateName, String status, Integer currentStep,
                              String createdBy, String createdByName, Instant createdAt, String returnReason, String returnedByName,
                              List<StepView> steps, String myPendingStepId, boolean canCancel,
                              /** ô người ký ở bước đang chờ của tôi phải điền trước khi ký (cột BGH chấm…) và giá trị hiện có */
                              List<MarkerFieldSchema> myFields, Map<String, Object> myValues) {}

    // ------------------------------------------------------------------ gửi ký

    /** Các bước ký của mẫu với người ký tìm được (để người gửi chọn khi có nhiều người / ô "người gửi chọn"). */
    @Transactional(readOnly = true)
    public List<PlanStep> plan(PlanRequest r) {
        var version = latest(r.templateId());
        var resolved = resolver.resolve(version, r.values() == null ? Map.of() : r.values(), r.context());
        User creator = access.currentUser();
        return flowFields(version).stream().map(f -> new PlanStep(f.signer().step(), f.name(), f.label(), f.signer().kind(), f.signer().role(),
                !MarkerValueValidator.empty(resolved.values().get(f.name())),
                "PICK".equals(f.signer().kind()) ? List.of() : candidates(f.signer(), resolved.context(), creator).stream()
                        .map(SignFlowService::candidate).toList())).toList();
    }

    @Transactional
    public RequestView create(CreateRequest r) {
        if (r.title() == null || r.title().isBlank() || r.title().length() > 255) throw new AppException(ErrorCode.INVALID_REQUEST, "Đặt tên văn bản (tối đa 255 ký tự).");
        var version = latest(r.templateId());
        var flow = flowFields(version);
        if (flow.isEmpty()) throw new AppException(ErrorCode.INVALID_REQUEST, "Mẫu chưa cấu hình người ký cho ô chữ ký nào.");
        User creator = access.currentUser();
        var resolved = resolver.resolve(version, r.values() == null ? Map.of() : r.values(), r.context());
        var required = resolved.warnings().stream().filter(TemplateSourceResolver.Issue::required).map(w -> w.path() + ": " + w.message()).toList();
        if (!required.isEmpty()) throw new MarkerTemplateValidationException(required);
        Set<String> flowNames = flow.stream().map(MarkerFieldSchema::name).collect(Collectors.toSet());
        var all = resolver.fields(version);
        // ô ký, tên / ngày người ký và ô của bước ký sau chỉ có khi ký; ô tự tính do server tính
        validator.validate(all.stream().filter(f -> !flowNames.contains(f.name()) && !signInfo(f) && f.fillStep() == null && f.compute() == null).toList(), resolved.values(), false);

        Map<String, String> picks = r.picks() == null ? Map.of() : r.picks();
        var request = SignRequest.builder().templateId(version.getFormTemplate().getId()).versionId(version.getId()).title(r.title().trim())
                .status(SignRequest.Status.SIGNING).createdBy(creator.getId()).build();
        Map<String, Object> values = new LinkedHashMap<>(resolved.values());
        all.stream().filter(f -> f.fillStep() != null).forEach(f -> values.remove(f.name()));
        values.putAll(computed(all, values));
        for (var f : flow) {
            boolean preSigned = !MarkerValueValidator.empty(values.get(f.name()));
            String assignee = preSigned ? null : assignee(f, resolved.context(), creator, picks.get(f.name()));
            var step = SignStep.builder().request(request).step(f.signer().step()).fieldName(f.name()).fieldLabel(f.label())
                    .signerKind(f.signer().kind()).signerRole(f.signer().role()).assigneeId(assignee)
                    .status(preSigned ? SignStep.Status.SIGNED : SignStep.Status.WAITING).build();
            if (preSigned) {
                step.setSignatureImage(String.valueOf(values.get(f.name())));
                step.setSignerName("(đã ký trong quy trình)");
                step.setSignedAt(Instant.now());
            }
            values.remove(f.name()); // chữ ký nằm ở bước ký, không nằm trong nội dung đóng băng
            request.getSteps().add(step);
        }
        request.setValuesJson(json(values));
        request.setContextJson(json(resolved.context()));
        request.setFingerprint(sha256(request.getValuesJson()));
        var saved = requests.saveAndFlush(request); // id first: the notifications link to it
        advance(saved);
        return view(requests.save(saved), creator);
    }

    private String assignee(MarkerFieldSchema f, SourceContext context, User creator, String pick) {
        if ("PICK".equals(f.signer().kind())) {
            if (pick == null || pick.isBlank()) throw new AppException(ErrorCode.INVALID_REQUEST, "Chọn người ký cho “" + f.label() + "”.");
            var user = users.findById(pick).filter(u -> !u.isDisabled())
                    .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Người ký của “" + f.label() + "” không tồn tại."));
            return user.getId();
        }
        var found = candidates(f.signer(), context, creator);
        if (found.isEmpty()) throw new AppException(ErrorCode.INVALID_REQUEST, "Không tìm thấy người ký cho “" + f.label() + "” (" + describe(f.signer()) + ").");
        if (found.size() == 1) return found.getFirst().getId();
        return found.stream().filter(u -> u.getId().equals(pick)).findFirst().map(User::getId)
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Có nhiều người phù hợp cho “" + f.label() + "” — chọn một người."));
    }

    /** Người có thể ký một ô theo cấu hình của mẫu và ngữ cảnh của văn bản. */
    List<User> candidates(MarkerFieldSchema.Signer signer, SourceContext ctx, User creator) {
        String departmentId = ctx != null && ctx.departmentId() != null ? ctx.departmentId() : EvaluationAccessPolicy.departmentOf(creator);
        List<User> out = switch (signer.kind()) {
            case "CREATOR" -> List.of(creator);
            case "SUBJECT" -> ctx == null || ctx.userId() == null ? List.of(creator) : users.findById(ctx.userId()).map(List::of).orElse(List.of());
            case "MEETING_SECRETARY" -> ctx == null || ctx.dossierId() == null ? List.of()
                    : dossiers.findById(ctx.dossierId()).map(d -> d.getMeetingSecretaryId()).flatMap(id -> id == null ? Optional.empty() : users.findById(id))
                        .map(List::of).orElse(List.of());
            case "PARTY_SECRETARY" -> {
                User subject = ctx == null || ctx.userId() == null ? creator : users.findById(ctx.userId()).orElse(creator);
                yield subject.getPartyCellId() == null ? List.of() : partyCells.findById(subject.getPartyCellId())
                        .map(c -> c.getSecretaryId()).flatMap(id -> id == null ? Optional.empty() : users.findById(id)).map(List::of).orElse(List.of());
            }
            case "UNIT_ROLE" -> {
                if (departmentId == null) yield List.of();
                // trưởng đơn vị đã gán (departments.head_user_id) là người ký của vai trò Trưởng khoa / Trưởng đơn vị
                var head = HEAD_ROLES.contains(signer.role()) ? departments.findById(departmentId).map(Department::getHeadUserId).flatMap(users::findById) : Optional.<User>empty();
                yield head.map(List::of).orElseGet(() -> users.findByDepartment_Id(departmentId).stream().filter(u -> hasRole(u, signer.role())).toList());
            }
            case "SCHOOL_ROLE" -> users.findByRoles_Name(signer.role());
            default -> List.of();
        };
        return out.stream().filter(u -> !u.isDisabled()).distinct().toList();
    }

    // ------------------------------------------------------------------ ký / trả lại / huỷ

    @Transactional
    public RequestView sign(String requestId, String stepId) {
        return sign(requestId, stepId, null);
    }

    /** values: các ô của bước này (fillStep = bước) người ký điền trước khi ký. */
    @Transactional
    public RequestView sign(String requestId, String stepId, Map<String, Object> filled) {
        User me = access.currentUser();
        var request = request(requestId);
        var step = pendingStepOf(request, stepId, me);
        if (me.getSignatureUrl() == null || me.getSignatureUrl().isBlank())
            throw new AppException(ErrorCode.INVALID_REQUEST, "Chưa có chữ ký trong Hồ sơ cá nhân — cập nhật chữ ký trước khi ký.");
        if (!request.getFingerprint().equals(sha256(request.getValuesJson())))
            throw new AppException(ErrorCode.INVALID_REQUEST, "Nội dung văn bản đã thay đổi sau khi gửi — không ký được.");
        var mine = stepFields(request, step.getStep());
        if (!mine.isEmpty()) {
            Map<String, Object> input = filled == null ? Map.of() : filled;
            validator.validate(mine, input, false);
            Map<String, Object> values = read(request.getValuesJson(), new TypeReference<>() {});
            for (var f : mine) { if (MarkerValueValidator.empty(input.get(f.name()))) values.remove(f.name()); else values.put(f.name(), input.get(f.name())); }
            values.putAll(computed(resolver.fields(versions.findById(request.getVersionId()).orElseThrow()), values));
            request.setValuesJson(json(values));
            request.setFingerprint(sha256(request.getValuesJson()));
        }
        step.setStatus(SignStep.Status.SIGNED);
        step.setSignatureImage(me.getSignatureUrl());
        step.setSignerName(me.getFullName());
        step.setSignedAt(Instant.now());
        step.setFingerprint(request.getFingerprint());
        advance(request);
        return view(requests.save(request), me);
    }

    @Transactional
    public RequestView giveBack(String requestId, String stepId, String reason) {
        User me = access.currentUser();
        var request = request(requestId);
        pendingStepOf(request, stepId, me);
        if (reason == null || reason.isBlank() || reason.length() > 1000) throw new AppException(ErrorCode.INVALID_REQUEST, "Ghi lý do trả lại (tối đa 1000 ký tự).");
        request.setStatus(SignRequest.Status.RETURNED);
        request.setReturnReason(reason.trim());
        request.setReturnedBy(me.getId());
        request.setUpdatedAt(Instant.now());
        notify(List.of(request.getCreatedBy()), request, "SIGN_RETURNED", "Văn bản bị trả lại: " + request.getTitle(),
                me.getFullName() + " trả lại: " + reason.trim(), "returned");
        return view(requests.save(request), me);
    }

    @Transactional
    public RequestView cancel(String requestId) {
        User me = access.currentUser();
        var request = request(requestId);
        if (!me.getId().equals(request.getCreatedBy()) || request.getStatus() != SignRequest.Status.SIGNING)
            throw new AppException(ErrorCode.INVALID_REQUEST, "Chỉ người lập huỷ được văn bản đang chờ ký.");
        request.setStatus(SignRequest.Status.CANCELLED);
        request.setUpdatedAt(Instant.now());
        return view(requests.save(request), me);
    }

    /** Ký xong cả bước hiện tại thì sang bước sau và báo cho người ký; hết bước thì hoàn tất. */
    void advance(SignRequest request) {
        request.setUpdatedAt(Instant.now());
        var waiting = request.getSteps().stream().filter(s -> s.getStatus() != SignStep.Status.SIGNED).toList();
        if (waiting.isEmpty()) {
            request.setStatus(SignRequest.Status.COMPLETED);
            request.setCurrentStep(null);
            notify(List.of(request.getCreatedBy()), request, "SIGN_COMPLETED", "Đã ký xong: " + request.getTitle(), "Tất cả người ký đã ký văn bản.", "done");
            return;
        }
        int next = waiting.stream().mapToInt(SignStep::getStep).min().orElseThrow();
        if (Objects.equals(request.getCurrentStep(), next)) return;
        request.setCurrentStep(next);
        var now = waiting.stream().filter(s -> s.getStep() == next).toList();
        now.forEach(s -> s.setStatus(SignStep.Status.PENDING));
        notify(now.stream().map(SignStep::getAssigneeId).filter(Objects::nonNull).distinct().toList(), request, "SIGN_REQUEST",
                "Văn bản chờ bạn ký: " + request.getTitle(), "Bước " + next + " của luồng ký đã tới lượt bạn.", "step" + next);
    }

    private void notify(List<String> userIds, SignRequest request, String type, String title, String content, String key) {
        if (userIds.isEmpty()) return;
        events.publishEvent(NotifyEvent.toUsers(userIds, type, title, content, "/evaluation/sign-requests/" + request.getId(), "SIGN:" + request.getId() + ":" + key));
    }

    private SignStep pendingStepOf(SignRequest request, String stepId, User me) {
        if (request.getStatus() != SignRequest.Status.SIGNING) throw new AppException(ErrorCode.INVALID_REQUEST, "Văn bản không còn chờ ký.");
        var step = request.getSteps().stream().filter(s -> s.getId().equals(stepId)).findFirst()
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Không tìm thấy ô ký."));
        if (!me.getId().equals(step.getAssigneeId())) throw new AppException(ErrorCode.UNAUTHORIZED, "Ô ký này không giao cho bạn.");
        if (step.getStatus() != SignStep.Status.PENDING) throw new AppException(ErrorCode.INVALID_REQUEST, "Chưa tới lượt ký ô này.");
        return step;
    }

    // ------------------------------------------------------------------ xem

    @Transactional(readOnly = true)
    public List<RequestView> list(String box) {
        User me = access.currentUser();
        List<SignRequest> rows = switch (box == null ? "waiting" : box) {
            case "mine" -> requests.findByCreatedByOrderByCreatedAtDesc(me.getId());
            case "all" -> {
                if (!access.isSchool()) throw new AppException(ErrorCode.UNAUTHORIZED);
                yield requests.findAllByOrderByCreatedAtDesc();
            }
            default -> requests.findAssignedTo(me.getId());
        };
        return rows.stream().map(r -> view(r, me)).toList();
    }

    @Transactional(readOnly = true)
    public RequestView get(String id) {
        User me = access.currentUser();
        return view(visible(request(id), me), me);
    }

    /** File Word hiện tại: nội dung đóng băng + chữ ký, họ tên, ngày ký của các ô đã ký. */
    @Transactional(readOnly = true)
    public byte[] document(String id) {
        User me = access.currentUser();
        var request = visible(request(id), me);
        Map<String, Object> values = read(request.getValuesJson(), new TypeReference<>() {});
        var signed = request.getSteps().stream().filter(s -> s.getStatus() == SignStep.Status.SIGNED).collect(Collectors.toMap(SignStep::getFieldName, s -> s, (a, b) -> a));
        signed.forEach((field, s) -> values.put(field, s.getSignatureImage()));
        var version = versions.findById(request.getVersionId()).orElseThrow(() -> new AppException(ErrorCode.TEMPLATE_VERSION_NOT_FOUND));
        for (var f : resolver.fields(version)) {
            if (!signInfo(f)) continue;
            var s = signed.get(f.source().params().get("field"));
            if (s == null) { values.put(f.name(), ""); continue; }
            values.put(f.name(), "signStepName".equals(f.source().key()) ? Objects.toString(s.getSignerName(), "")
                    : date(s.getSignedAt(), f.source().params().getOrDefault("part", "FULL")));
        }
        SourceContext context = request.getContextJson() == null ? null : read(request.getContextJson(), new TypeReference<>() {});
        return documents.preview(request.getTemplateId(), request.getVersionId(), values, context);
    }

    private SignRequest visible(SignRequest r, User me) {
        boolean mine = me.getId().equals(r.getCreatedBy()) || r.getSteps().stream().anyMatch(s -> me.getId().equals(s.getAssigneeId()));
        if (!mine && !access.isSchool()) throw new AppException(ErrorCode.UNAUTHORIZED, "Bạn không xem được văn bản này.");
        return r;
    }

    RequestView view(SignRequest r, User me) {
        Map<String, String> names = new HashMap<>();
        java.util.function.Function<String, String> name = id -> id == null ? null
                : names.computeIfAbsent(id, k -> users.findById(k).map(User::getFullName).orElse(k));
        var steps = r.getSteps().stream().map(s -> new StepView(s.getId(), s.getStep(), s.getFieldName(), s.getFieldLabel(), s.getSignerKind(),
                s.getSignerRole(), s.getAssigneeId(), name.apply(s.getAssigneeId()), s.getStatus().name(), s.getSignerName(), s.getSignedAt())).toList();
        String mine = r.getStatus() != SignRequest.Status.SIGNING ? null : r.getSteps().stream()
                .filter(s -> s.getStatus() == SignStep.Status.PENDING && me.getId().equals(s.getAssigneeId())).map(SignStep::getId).findFirst().orElse(null);
        var version = versions.findById(r.getVersionId()).orElse(null);
        String templateName = version == null ? null : version.getFormTemplate().getName();
        List<MarkerFieldSchema> myFields = List.of();
        Map<String, Object> myValues = Map.of();
        if (mine != null && version != null) {
            int stepNo = r.getSteps().stream().filter(s -> s.getId().equals(mine)).findFirst().orElseThrow().getStep();
            myFields = stepFields(r, stepNo);
            Map<String, Object> all = read(r.getValuesJson(), new TypeReference<>() {});
            myValues = new LinkedHashMap<>();
            for (var f : myFields) if (all.get(f.name()) != null) myValues.put(f.name(), all.get(f.name()));
        }
        return new RequestView(r.getId(), r.getTitle(), r.getTemplateId(), templateName, r.getStatus().name(), r.getCurrentStep(), r.getCreatedBy(),
                name.apply(r.getCreatedBy()), r.getCreatedAt(), r.getReturnReason(), name.apply(r.getReturnedBy()), steps, mine,
                r.getStatus() == SignRequest.Status.SIGNING && me.getId().equals(r.getCreatedBy()), myFields, myValues);
    }

    // ------------------------------------------------------------------ tiện ích

    private SignRequest request(String id) {
        return requests.findById(id).orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Không tìm thấy văn bản."));
    }

    private TemplateVersion latest(String templateId) {
        var version = versions.findTopByFormTemplateIdOrderByVersionNumberDesc(templateId)
                .orElseThrow(() -> new AppException(ErrorCode.TEMPLATE_VERSION_NOT_FOUND));
        if (!TemplateModuleAccess.isEes(version.getFormTemplate().getTemplateType()))
            throw new AppException(ErrorCode.INVALID_REQUEST, "Luồng ký dùng cho biểu mẫu đánh giá viên chức / thi đua.");
        return version;
    }

    /** Ô chữ ký có người ký, theo thứ tự bước. */
    private List<MarkerFieldSchema> flowFields(TemplateVersion version) {
        return resolver.fields(version).stream().filter(f -> "signature".equals(f.type()) && f.signer() != null)
                .sorted(Comparator.comparingInt((MarkerFieldSchema f) -> f.signer().step()).thenComparing(MarkerFieldSchema::name)).toList();
    }

    /** Ô do người ký ở bước này điền. */
    private List<MarkerFieldSchema> stepFields(SignRequest request, int step) {
        return versions.findById(request.getVersionId()).map(resolver::fields).orElse(List.of()).stream()
                .filter(f -> f.fillStep() != null && f.fillStep() == step).toList();
    }

    /** Ô tự tính (tổng điểm…): server tính lại; chọn nhiều mức trong một nhóm "chọn 1" thì báo lỗi. */
    private static Map<String, Object> computed(List<MarkerFieldSchema> fields, Map<String, Object> values) {
        var result = fit.iuh.innovation.service.form.marker.ComputedFields.apply(fields, values);
        if (!result.issues().isEmpty()) throw new MarkerTemplateValidationException(result.issues());
        Map<String, Object> out = new LinkedHashMap<>();
        for (var f : fields) if (f.compute() != null) out.put(f.name(), result.values().get(f.name()));
        return out;
    }

    static boolean signInfo(MarkerFieldSchema f) {
        return f.source() != null && "system".equals(f.source().kind()) && Set.of("signStepName", "signStepDate").contains(f.source().key())
                && f.source().params() != null;
    }

    private static boolean hasRole(User u, String role) {
        return u.getRoles() != null && u.getRoles().stream().anyMatch(r -> r.getName().equals(role));
    }

    private static Candidate candidate(User u) {
        return new Candidate(u.getId(), u.getFullName(), u.getDepartment() == null ? null : u.getDepartment().getDepartmentName());
    }

    private static String describe(MarkerFieldSchema.Signer s) {
        return switch (s.kind()) {
            case "CREATOR" -> "người lập";
            case "SUBJECT" -> "người được đánh giá";
            case "MEETING_SECRETARY" -> "thư ký cuộc họp — chọn hồ sơ thi đua đã có thư ký";
            case "PARTY_SECRETARY" -> "bí thư chi bộ — người được đánh giá chưa thuộc chi bộ có bí thư";
            case "UNIT_ROLE" -> "vai trò " + s.role() + " trong đơn vị";
            case "SCHOOL_ROLE" -> "vai trò " + s.role();
            default -> s.kind();
        };
    }

    static String date(Instant at, String part) {
        if (at == null) return "";
        var d = at.atZone(VN).toLocalDate();
        return switch (part) {
            case "DAY" -> String.format("%02d", d.getDayOfMonth());
            case "MONTH" -> String.format("%02d", d.getMonthValue());
            case "YEAR" -> String.valueOf(d.getYear());
            default -> DateTimeFormatter.ofPattern("dd/MM/yyyy").format(d);
        };
    }

    private static String json(Object value) {
        try { return JSON.writeValueAsString(value); } catch (Exception e) { throw new IllegalStateException(e); }
    }

    private static <T> T read(String json, TypeReference<T> type) {
        try { return JSON.readValue(json, type); } catch (Exception e) { throw new IllegalStateException(e); }
    }

    static String sha256(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
