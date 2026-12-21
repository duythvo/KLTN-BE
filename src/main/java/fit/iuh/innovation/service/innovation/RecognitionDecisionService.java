package fit.iuh.innovation.service.innovation;

import fit.iuh.innovation.entity.Innovation;
import fit.iuh.innovation.entity.InnovationRound;
import fit.iuh.innovation.entity.RecognitionDecision;
import fit.iuh.innovation.entity.enums.InnovationStatus;
import fit.iuh.innovation.repository.innovation.InnovationRepository;
import fit.iuh.innovation.repository.innovation.InnovationRoundRepository;
import fit.iuh.innovation.repository.innovation.RecognitionDecisionRepository;
import fit.iuh.notification.Notification;
import fit.iuh.notification.NotificationService;
import fit.iuh.shared.configuration.StorageProperties;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.service.storage.FileStorageService;
import java.io.ByteArrayInputStream;
import java.time.LocalDate;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Công bố sáng kiến: QLKH chọn nhiều sáng kiến Trường đã duyệt của một đợt, nhập số quyết định,
 * ngày ký và file PDF đã ký — chỉ khi đó các sáng kiến mới chuyển "Đã công nhận" (không còn tự công
 * bố khi tới giai đoạn Công bố).
 */
@Service
@RequiredArgsConstructor
public class RecognitionDecisionService {
    private final RecognitionDecisionRepository decisions;
    private final InnovationRepository innovations;
    private final InnovationRoundRepository rounds;
    private final FileStorageService storage;
    private final StorageProperties properties;
    private final NotificationService notifications;

    /** Báo AI cập nhật kho đối chiếu (bài vừa được công nhận) — không có trong test đơn vị. */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.context.ApplicationEventPublisher events;

    /** Sáng kiến Trường đã duyệt, đang chờ có quyết định công nhận. */
    public record Pending(
            String innovationId,
            String innovationName,
            String authorName,
            String departmentName,
            String roundId,
            String roundName) {}

    /** Một sáng kiến trong quyết định công nhận. */
    public record Item(
            String innovationId, String innovationName, String authorName, String departmentName) {}

    /** Một quyết định công nhận đã ban hành và các sáng kiến của nó. */
    public record View(
            String id,
            String roundId,
            String roundName,
            String decisionNumber,
            LocalDate issuedDate,
            String fileName,
            String createdBy,
            Date createdAt,
            List<Item> innovations) {}

    /** File PDF quyết định để tải về. */
    public record StoredFile(org.springframework.core.io.Resource resource, String name) {}

    /** Sáng kiến Trường đã duyệt, chưa có quyết định công bố (lọc theo đợt nếu có). */
    @Transactional(readOnly = true)
    public List<Pending> pending(String roundId) {
        return pending(roundId, null);
    }

    /** q: tìm theo tên sáng kiến, tác giả hoặc khoa (không phân biệt hoa thường). */
    @Transactional(readOnly = true)
    public List<Pending> pending(String roundId, String q) {
        return innovations.findPendingRecognition(blank(roundId) ? null : roundId).stream()
                .map(
                        i ->
                                new Pending(
                                        i.getId(),
                                        i.getInnovationName(),
                                        author(i),
                                        department(i),
                                        i.getInnovationRound() == null
                                                ? null
                                                : i.getInnovationRound().getId(),
                                        i.getInnovationRound() == null
                                                ? null
                                                : i.getInnovationRound().getName()))
                .filter(p -> matches(q, p.innovationName(), p.authorName(), p.departmentName()))
                .toList();
    }

    /** Các quyết định công nhận (lọc theo đợt nếu có). */
    @Transactional(readOnly = true)
    public List<View> list(String roundId) {
        return list(roundId, null);
    }

    /** q: tìm theo số quyết định hoặc tên / tác giả / khoa của sáng kiến trong quyết định. */
    @Transactional(readOnly = true)
    public List<View> list(String roundId, String q) {
        List<RecognitionDecision> list = decisions.findAllByRound(blank(roundId) ? null : roundId);
        if (list.isEmpty()) return List.of();
        Map<String, List<Item>> byDecision = new HashMap<>();
        for (Innovation i :
                innovations.findByRecognitionDecisionIds(
                        list.stream().map(RecognitionDecision::getId).toList()))
            byDecision
                    .computeIfAbsent(i.getRecognitionDecision().getId(), k -> new ArrayList<>())
                    .add(new Item(i.getId(), i.getInnovationName(), author(i), department(i)));
        return list.stream()
                .map(d -> view(d, byDecision.getOrDefault(d.getId(), List.of())))
                .filter(
                        v ->
                                matches(q, v.decisionNumber())
                                        || v.innovations().stream()
                                                .anyMatch(
                                                        i ->
                                                                matches(
                                                                        q,
                                                                        i.innovationName(),
                                                                        i.authorName(),
                                                                        i.departmentName())))
                .toList();
    }

    @Transactional
    @CacheEvict(
            value = {"innovations", "innovation", "innovation-rounds", "innovation-round"},
            allEntries = true)
    /**
     * Ban hành quyết định công nhận: các sáng kiến được chọn chuyển sang "Đã công nhận".
     *
     * <p>Kiểm tra: có số quyết định (≤ 100 ký tự, không trùng trong năm), ngày ký không sau hôm
     * nay, có file PDF, ít nhất một sáng kiến; mỗi sáng kiến thuộc đợt, đủ điều kiện và chưa có
     * quyết định. Báo tác giả / đồng tác giả và cập nhật kho đối chiếu AI.
     */
    public View publish(
            String roundId,
            String decisionNumber,
            LocalDate issuedDate,
            List<String> innovationIds,
            MultipartFile file) {
        InnovationRound round =
                rounds.findById(roundId)
                        .orElseThrow(() -> new AppException(ErrorCode.INNOVATION_ROUND_NOT_FOUND));
        String number = decisionNumber == null ? "" : decisionNumber.strip();
        if (number.isEmpty()) throw invalid("Nhập số quyết định.");
        if (number.length() > 100) throw invalid("Số quyết định tối đa 100 ký tự.");
        if (issuedDate == null) throw invalid("Nhập ngày ký quyết định.");
        if (issuedDate.isAfter(InnovationSchedule.today()))
            throw invalid("Ngày ký không được sau hôm nay.");
        if (decisions.existsNumberInYear(number, issuedDate.getYear()))
            throw invalid(
                    "Số quyết định " + number + " đã dùng trong năm " + issuedDate.getYear() + ".");
        Set<String> ids = new LinkedHashSet<>(innovationIds == null ? List.of() : innovationIds);
        ids.removeIf(id -> id == null || id.isBlank());
        if (ids.isEmpty()) throw invalid("Chọn ít nhất một sáng kiến để công bố.");
        List<Innovation> picked = innovations.findAllById(ids);
        if (picked.size() != ids.size()) throw invalid("Có sáng kiến không tồn tại.");
        for (Innovation i : picked) {
            if (i.getInnovationRound() == null || !roundId.equals(i.getInnovationRound().getId()))
                throw invalid("“" + i.getInnovationName() + "” không thuộc đợt này.");
            boolean ready =
                    i.getStatus() == InnovationStatus.TRUONG_APPROVED
                            || (!i.isScore()
                                    && i.getStatus()
                                            == InnovationStatus
                                                    .KHOA_APPROVED); // không chấm điểm: Khoa duyệt
            // là đủ
            if (!ready || i.getRecognitionDecision() != null)
                throw invalid(
                        "“" + i.getInnovationName() + "” chưa được Trường duyệt hoặc đã công bố.");
        }
        byte[] bytes = DecisionFileServiceImpl.readPdf(file, properties.getMaxFileSize());
        String name = DecisionFileServiceImpl.cleanName(file.getOriginalFilename());
        String key =
                storage.store(
                        new ByteArrayInputStream(bytes),
                        "recognition-decisions/" + UUID.randomUUID(),
                        name);

        RecognitionDecision decision =
                decisions.save(
                        RecognitionDecision.builder()
                                .innovationRound(round)
                                .decisionNumber(number)
                                .issuedDate(issuedDate)
                                .filePath(key)
                                .fileName(name)
                                .createdBy(actor())
                                .createdAt(new Date())
                                .build());
        List<NotificationService.Message> messages = new ArrayList<>();
        for (Innovation i : picked) {
            i.setStatus(InnovationStatus.FINAL_APPROVED);
            i.setRecognitionDecision(decision);
            Set<String> people = new LinkedHashSet<>();
            if (i.getUser() != null) people.add(i.getUser().getId());
            if (i.getCoInnovation() != null)
                i.getCoInnovation()
                        .forEach(
                                c -> {
                                    if (c.getUser() != null) people.add(c.getUser().getId());
                                });
            people.forEach(
                    userId ->
                            messages.add(
                                    new NotificationService.Message(
                                            userId,
                                            "Sáng kiến được công nhận",
                                            "“"
                                                    + i.getInnovationName()
                                                    + "” được công nhận theo Quyết định số "
                                                    + number
                                                    + " ngày "
                                                    + issuedDate.format(
                                                            java.time.format.DateTimeFormatter
                                                                    .ofPattern("dd/MM/yyyy"))
                                                    + ".",
                                            Notification.Type.INNOVATION_RECOGNIZED,
                                            "/innovations/" + i.getId(),
                                            "recognized:" + i.getId() + ":" + userId)));
        }
        innovations.saveAll(picked);
        if (!messages.isEmpty()) notifications.send(messages);
        if (events != null)
            picked.forEach(
                    i ->
                            events.publishEvent(
                                    new fit.iuh.innovation.ai.AiEvents.InnovationChanged(
                                            i.getId())));
        return view(
                decision,
                picked.stream()
                        .map(
                                i ->
                                        new Item(
                                                i.getId(),
                                                i.getInnovationName(),
                                                author(i),
                                                department(i)))
                        .toList());
    }

    /** File PDF của một quyết định công nhận. */
    @Transactional(readOnly = true)
    public StoredFile download(String id) {
        RecognitionDecision d =
                decisions
                        .findById(id)
                        .orElseThrow(() -> invalid("Không tìm thấy quyết định công bố."));
        return new StoredFile(storage.loadAsResource(d.getFilePath()), d.getFileName());
    }

    private static View view(RecognitionDecision d, List<Item> items) {
        return new View(
                d.getId(),
                d.getInnovationRound().getId(),
                d.getInnovationRound().getName(),
                d.getDecisionNumber(),
                d.getIssuedDate(),
                d.getFileName(),
                d.getCreatedBy(),
                d.getCreatedAt(),
                items);
    }

    private static String author(Innovation i) {
        return i.getUser() == null ? null : i.getUser().getFullName();
    }

    private static String department(Innovation i) {
        return i.getUser() == null || i.getUser().getDepartment() == null
                ? null
                : i.getUser().getDepartment().getDepartmentName();
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }

    private static boolean matches(String q, String... values) {
        if (blank(q)) return true;
        String needle = q.strip().toLowerCase(java.util.Locale.ROOT);
        for (String v : values)
            if (v != null && v.toLowerCase(java.util.Locale.ROOT).contains(needle)) return true;
        return false;
    }

    private static AppException invalid(String message) {
        return new AppException(ErrorCode.INVALID_REQUEST, message);
    }

    private static String actor() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        return auth == null ? null : auth.getName();
    }
}
