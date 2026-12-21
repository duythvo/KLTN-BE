package fit.iuh.innovation.service.innovation.impl;

import fit.iuh.innovation.dto.request.innovation.InnovationAttachmentRequest;
import fit.iuh.innovation.dto.request.innovation.InnovationCoInnovationRequest;
import fit.iuh.innovation.dto.request.innovation.InnovationCreateRequest;
import fit.iuh.innovation.dto.response.InnovationRoundResponse;
import fit.iuh.innovation.dto.response.innovation.InnovationResponse;
import fit.iuh.innovation.dto.response.innovation.InnovationStatisticsResponse;
import fit.iuh.innovation.entity.*;
import fit.iuh.innovation.entity.enums.FileTypeEnum;
import fit.iuh.innovation.entity.enums.InnovationStatus;
import fit.iuh.innovation.mapper.InnovationMapper;
import fit.iuh.innovation.repository.AttachmentRepository;
import fit.iuh.innovation.repository.CoInnovationRepository;
import fit.iuh.innovation.repository.council.CouncilInnovationRepository;
import fit.iuh.innovation.repository.innovation.InnovationRepository;
import fit.iuh.innovation.repository.innovation.InnovationRoundRepository;
import fit.iuh.innovation.service.innovation.InnovationService;
import fit.iuh.innovation.service.innovation.support.InnovationSchedule;
import fit.iuh.shared.constant.PredefinedRole;
import fit.iuh.shared.dto.response.PageResponse;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.repository.department.DepartmentRepository;
import fit.iuh.shared.repository.user.UserRepository;
import java.util.*;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.CachePut;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cài đặt {@link InnovationService}. Mỗi thay đổi hồ sơ (khác nháp) phát sự kiện cho AI kiểm tra
 * trùng.
 */
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Slf4j
public class InnovationServiceImpl implements InnovationService {
    InnovationRepository innovationRepository;
    fit.iuh.innovation.service.innovation.support.InnovationAccess innovationAccess;
    AttachmentRepository attachmentRepository;
    CoInnovationRepository coInnovationRepository;
    InnovationRoundRepository innovationRoundRepository;
    DepartmentRepository departmentRepository;
    UserRepository userRepository;
    InnovationMapper innovationMapper;
    CouncilInnovationRepository councilInnovationRepository;
    fit.iuh.innovation.repository.form.FormTemplateRepository formTemplateRepository;
    fit.iuh.innovation.repository.form.GeneratedDocumentRepository generatedDocumentRepository;
    fit.iuh.innovation.service.form.MarkerDocumentService markerDocumentService;

    /**
     * AI kiểm tra trùng (Phase 19): phát sự kiện, xử lý sau commit. Field injection để test dựng
     * bằng mock không cần đổi.
     */
    @lombok.experimental.NonFinal
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    org.springframework.context.ApplicationEventPublisher events;

    /**
     * Nộp trễ trong lúc khoa đang chấm: bài tự vào hội đồng khoa đang mở. Field injection (lazy) để
     * test dựng bằng mock không cần đổi.
     */
    @lombok.experimental.NonFinal
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    @org.springframework.context.annotation.Lazy
    fit.iuh.innovation.service.council.CouncilDistributionService distribution;

    /** Id khoa của người dùng (null nếu chưa có khoa). */
    private static String departmentOf(User user) {
        return user == null || user.getDepartment() == null ? null : user.getDepartment().getId();
    }

    /** Khoa của người đang đăng nhập (null nếu chưa đăng nhập / chưa có khoa → theo lịch đợt). */
    private String currentDepartment() {
        try {
            return departmentOf(getCurrentUser());
        } catch (AppException | NullPointerException noUser) {
            return null;
        }
    }

    /**
     * Khoa đã sang giai đoạn Chấm mà vẫn cho nộp (gia hạn): đưa bài vừa nộp vào hội đồng khoa đang
     * mở.
     */
    private void placeLateSubmission(Innovation innovation) {
        if (distribution == null
                || innovation.getStatus() != InnovationStatus.SUBMITTED
                || innovation.getInnovationRound() == null) return;
        String dept = departmentOf(innovation.getUser());
        var own = innovation.getInnovationRound().scheduleOf(dept);
        // lịch khoa: khoa đang chấm; lịch đợt: đang trong khoảng nộp trễ chồng lên Chấm cấp Khoa
        boolean scoring =
                own != null
                        ? own.scoringOpen(today())
                        : InnovationSchedule.canScore(
                                innovation.getInnovationRound(),
                                fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum.KHOA,
                                today());
        if (!scoring) return;
        var result =
                distribution.distribute(
                        innovation.getInnovationRound().getId(),
                        fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum.KHOA,
                        dept,
                        false,
                        innovation.getCreatedBy(),
                        true);
        log.info(
                "Nộp trễ {}: đưa vào hội đồng khoa {} bài; {}",
                innovation.getId(),
                result.assigned(),
                result.warnings());
    }

    /**
     * Gọi sau mỗi lần lưu: lần đầu chuyển sang Đã nộp thì ghi thời điểm nộp và cờ nộp trễ; bài khác
     * nháp thì phát sự kiện để AI kiểm tra trùng (xử lý sau commit).
     */
    private void aiChanged(Innovation innovation) {
        if (innovation.getStatus() == InnovationStatus.SUBMITTED
                && innovation.getSubmittedAt() == null) {
            innovation.setSubmittedAt(new Date());
            innovation.setLateSubmitted(
                    InnovationSchedule.isLateSubmission(
                            innovation.getInnovationRound(),
                            departmentOf(innovation.getUser()),
                            today()));
        }
        if (events != null && innovation.getStatus() != InnovationStatus.DRAFT)
            events.publishEvent(
                    new fit.iuh.innovation.event.AiEvents.InnovationChanged(innovation.getId()));
    }

    @Override
    @Transactional
    @CacheEvict(value = "innovations", allEntries = true)
    public InnovationResponse createInnovation(InnovationCreateRequest request) {
        User currentUser = getCurrentUser();
        if (request.isScore() == null)
            throw new fit.iuh.shared.exception.MarkerTemplateValidationException(
                    "Vui lòng chọn có chấm điểm hoặc không chấm điểm.");

        if (!isValidAction(request.action())) {
            throw new AppException(ErrorCode.INVALID_KEY);
        }

        Innovation innovation =
                Innovation.builder()
                        .innovationName(request.innovationName().trim())
                        .basicText(request.basicText())
                        .status(
                                request.action() != null
                                                && request.action().equalsIgnoreCase("SUBMIT")
                                        ? InnovationStatus.SUBMITTED
                                        : InnovationStatus.DRAFT)
                        .isScore(Boolean.TRUE.equals(request.isScore()))
                        .createdBy(currentUser.getPersonalId())
                        .updateBy(currentUser.getPersonalId())
                        .user(currentUser)
                        .build();

        InnovationRound round = resolveRound(null, request.innovationRoundId());
        InnovationSchedule.requireSubmission(round, departmentOf(currentUser), today());
        if (innovation.getStatus() == InnovationStatus.SUBMITTED) requireForms(round, null);
        innovation.setInnovationRound(round);
        innovation = innovationRepository.save(innovation);

        saveAttachments(innovation, request.attachments());
        saveCoInnovations(innovation, request.coInnovations());
        aiChanged(innovation);
        placeLateSubmission(innovation);

        return innovationMapper.toInnovationResponse(innovation);
    }

    @Override
    @Transactional
    @Caching(
            evict = {@CacheEvict(value = "innovations", allEntries = true)},
            put = {@CachePut(value = "innovation", key = "#innovationId")})
    public InnovationResponse submitInnovation(String innovationId) {
        Innovation innovation =
                innovationRepository
                        .findById(innovationId)
                        .orElseThrow(() -> new AppException(ErrorCode.INNOVATION_NOT_FOUND));
        User currentUser = getCurrentUser();

        if (!Objects.equals(innovation.getCreatedBy(), currentUser.getPersonalId())) {
            throw new AppException(ErrorCode.UNAUTHORIZED);
        }

        if (innovation.getStatus() != InnovationStatus.DRAFT) {
            throw new AppException(ErrorCode.INNOVATION_NOT_DRAFT);
        }

        InnovationRound activeRound = resolveRound(innovation.getInnovationRound(), null);
        InnovationSchedule.requireSubmission(
                activeRound, departmentOf(innovation.getUser()), today());
        requireForms(activeRound, innovation.getId());
        innovation.setInnovationRound(activeRound);

        innovation.setStatus(InnovationStatus.SUBMITTED);
        aiChanged(innovation);
        placeLateSubmission(innovation);
        return innovationMapper.toInnovationResponse(innovation);
    }

    @Override
    @Cacheable(
            value = "innovations",
            key =
                    "'my:' + T(org.springframework.security.core.context.SecurityContextHolder).getContext().getAuthentication().getName() + ':' + #status + ':' + #keyword + ':' + #pageable.pageNumber + ':' + #pageable.pageSize")
    @Transactional(readOnly = true)
    public PageResponse<InnovationResponse> getMyInnovations(
            Pageable pageable, String status, String keyword) {
        return getMyInnovations(pageable, status, keyword, null, null);
    }

    /**
     * Sáng kiến của tôi, lọc đợt / loại (SCORE, NO_SCORE) ở server để số đếm và trang khớp dữ liệu.
     */
    @Override
    @Transactional(readOnly = true)
    public PageResponse<InnovationResponse> getMyInnovations(
            Pageable pageable, String status, String keyword, String roundId, String scoreType) {
        User currentUser = getCurrentUser();
        Page<Innovation> page =
                innovationRepository.searchMyInnovations(
                        currentUser.getId(), roundId, scoreType, status, keyword, pageable);
        return PageResponse.from(page.map(innovationMapper::toInnovationResponse));
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<InnovationResponse> getDepartmentInnovations(
            Pageable pageable, String roundId, String status, String keyword) {
        User currentUser = getCurrentUser();
        String departmentId =
                currentUser.getDepartment() != null ? currentUser.getDepartment().getId() : null;
        if (departmentId == null) {
            return PageResponse.from(Page.empty(pageable));
        }
        Page<Innovation> page =
                innovationRepository.searchDepartmentInnovations(
                        departmentId, roundId, status, keyword, pageable);
        return PageResponse.from(page.map(innovationMapper::toInnovationResponse));
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<InnovationResponse> getAllInnovations(
            Pageable pageable, String departmentId, String roundId, String status, String keyword) {
        Page<Innovation> page =
                innovationRepository.searchAllInnovations(
                        departmentId, roundId, status, keyword, pageable);
        return PageResponse.from(page.map(innovationMapper::toInnovationResponse));
    }

    @Override
    @Transactional(readOnly = true)
    public InnovationResponse getInnovationById(String innovationId) {
        Innovation innovation =
                innovationRepository
                        .findById(innovationId)
                        .orElseThrow(() -> new AppException(ErrorCode.INNOVATION_NOT_FOUND));
        innovationAccess.requireRead(innovation);
        return innovationMapper.toInnovationResponse(innovation);
    }

    @Override
    @Transactional
    @Caching(
            evict = {@CacheEvict(value = "innovations", allEntries = true)},
            put = {@CachePut(value = "innovation", key = "#innovationId")})
    public InnovationResponse updateInnovation(
            String innovationId, InnovationCreateRequest request) {
        Innovation innovation =
                innovationRepository
                        .findById(innovationId)
                        .orElseThrow(() -> new AppException(ErrorCode.INNOVATION_NOT_FOUND));
        User currentUser = getCurrentUser();
        if (!Objects.equals(innovation.getCreatedBy(), currentUser.getPersonalId())) {
            throw new AppException(ErrorCode.UNAUTHORIZED);
        }
        // nộp rồi vẫn sửa được khi chưa vào hội đồng và còn trong hạn nộp;
        // quá hạn (kể cả đang nộp trễ) là khoá
        boolean wasSubmitted = innovation.getStatus() == InnovationStatus.SUBMITTED;
        if (!authorCanEdit(innovation))
            throw new fit.iuh.shared.exception.MarkerTemplateValidationException(
                    wasSubmitted
                            ? "Đã quá hạn nộp, không thể chỉnh sửa sáng kiến đã nộp."
                            : "Sáng kiến đã nộp, không thể chỉnh sửa.");
        if (!isValidAction(request.action())) throw new AppException(ErrorCode.INVALID_KEY);
        InnovationRound round =
                resolveRound(innovation.getInnovationRound(), request.innovationRoundId());
        InnovationSchedule.requireSubmission(round, departmentOf(innovation.getUser()), today());
        innovation.setInnovationRound(round);
        innovation.setInnovationName(request.innovationName().trim());
        innovation.setBasicText(request.basicText());
        if (request.isScore() != null) innovation.setScore(request.isScore());
        // bài đã nộp sửa xong vẫn là đã nộp (phải còn đủ biểu mẫu), không quay về nháp
        boolean submitting =
                wasSubmitted
                        || request.action() != null && request.action().equalsIgnoreCase("SUBMIT");
        if (submitting) requireForms(round, innovation.getId());
        innovation.setStatus(submitting ? InnovationStatus.SUBMITTED : InnovationStatus.DRAFT);
        innovation.setUpdateBy(currentUser.getPersonalId());
        if (request.coInnovations() != null) syncCoInnovations(innovation, request.coInnovations());
        innovation = innovationRepository.save(innovation);
        aiChanged(innovation);
        placeLateSubmission(innovation);
        return innovationMapper.toInnovationResponse(innovation);
    }

    @Override
    @Cacheable(value = "innovation", key = "'statistics'")
    public InnovationStatisticsResponse getStatistics() {
        List<Object[]> statusCounts = innovationRepository.countByStatusGroup();

        long totalInnovations = 0;
        long approved = 0;
        long pending = 0;
        long rejected = 0;
        Map<String, Long> statusMap = new LinkedHashMap<>();

        for (Object[] row : statusCounts) {
            String status = (String) row[0];
            Long count = ((Number) row[1]).longValue();
            totalInnovations += count;
            statusMap.put(status, count);

            switch (status) {
                case "KHOA_APPROVED", "TRUONG_APPROVED", "FINAL_APPROVED" -> approved += count;
                case "KHOA_REJECTED", "TRUONG_REJECTED" -> rejected += count;
                default -> pending += count;
            }
        }

        long finalTotal = totalInnovations;
        long finalApproved = approved;
        long finalPending = pending;
        long finalRejected = rejected;

        List<InnovationStatisticsResponse.StatusRatio> byStatus =
                statusMap.entrySet().stream()
                        .map(
                                entry ->
                                        InnovationStatisticsResponse.StatusRatio.builder()
                                                .status(entry.getKey())
                                                .count(entry.getValue())
                                                .percentage(
                                                        finalTotal > 0
                                                                ? Math.round(
                                                                                entry.getValue()
                                                                                        * 10000.0
                                                                                        / finalTotal)
                                                                        / 100.0
                                                                : 0)
                                                .build())
                        .toList();

        List<InnovationStatisticsResponse.MonthlyCount> newPerMonth =
                innovationRepository.countNewPerMonth().stream()
                        .map(
                                row ->
                                        InnovationStatisticsResponse.MonthlyCount.builder()
                                                .month((String) row[0])
                                                .count(((Number) row[1]).longValue())
                                                .build())
                        .toList();

        return InnovationStatisticsResponse.builder()
                .totalInnovations(finalTotal)
                .approved(finalApproved)
                .pending(finalPending)
                .rejected(finalRejected)
                .newPerMonth(newPerMonth)
                .byStatus(byStatus)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public InnovationRoundResponse checkInnovationRound() {
        InnovationRound innovationRound = getActiveRound();
        return innovationMapper.toInnovationRoundResponse(innovationRound);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<InnovationResponse> getStageInnovations(
            fit.iuh.innovation.service.innovation.InnovationListStage.Scope scope,
            String stageKey,
            Pageable pageable,
            String departmentId,
            String roundId,
            String status,
            String keyword) {
        var stage = fit.iuh.innovation.service.innovation.InnovationListStage.of(scope, stageKey);
        String department = listDepartment(scope, departmentId);
        if (scope == fit.iuh.innovation.service.innovation.InnovationListStage.Scope.FACULTY
                && department == null) return PageResponse.from(Page.empty(pageable));
        var statuses = stage.query(blankToNull(status));
        if (statuses.isEmpty()) return PageResponse.from(Page.empty(pageable));
        return PageResponse.from(
                innovationRepository
                        .searchByStage(
                                statuses,
                                stage.scored(),
                                department,
                                blankToNull(roundId),
                                blankToNull(keyword),
                                pageable)
                        .map(innovationMapper::toInnovationResponse));
    }

    @Override
    @Transactional(readOnly = true)
    public java.util.Map<String, Long> getStageCounts(
            fit.iuh.innovation.service.innovation.InnovationListStage.Scope scope,
            String departmentId,
            String roundId) {
        var stages = fit.iuh.innovation.service.innovation.InnovationListStage.of(scope);
        java.util.Map<String, Long> counts = new java.util.LinkedHashMap<>();
        stages.forEach(s -> counts.put(s.key(), 0L));
        String department = listDepartment(scope, departmentId);
        if (scope == fit.iuh.innovation.service.innovation.InnovationListStage.Scope.FACULTY
                && department == null) return counts;
        for (Object[] row :
                innovationRepository.dashboardCounts(blankToNull(roundId), department, null)) {
            InnovationStatus rowStatus = (InnovationStatus) row[2];
            boolean scored = (Boolean) row[3];
            long count = (Long) row[4];
            for (var s : stages)
                if (s.contains(rowStatus, scored)) counts.merge(s.key(), count, Long::sum);
        }
        return counts;
    }

    /**
     * Khoa áp dụng cho danh sách: cấp Khoa luôn là khoa của người xem; cấp Trường lọc theo khoa bất
     * kỳ.
     */
    private String listDepartment(
            fit.iuh.innovation.service.innovation.InnovationListStage.Scope scope,
            String departmentId) {
        if (scope == fit.iuh.innovation.service.innovation.InnovationListStage.Scope.SCHOOL)
            return blankToNull(departmentId);
        User currentUser = getCurrentUser();
        return currentUser.getDepartment() == null ? null : currentUser.getDepartment().getId();
    }

    /** Chuỗi rỗng / toàn khoảng trắng → null; còn lại bỏ khoảng trắng hai đầu. */
    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    @Override
    @Transactional(readOnly = true)
    public List<InnovationRoundResponse> getAcceptingRounds() {
        var today = today();
        String dept = currentDepartment();
        return innovationRoundRepository.findAll().stream()
                .filter(round -> InnovationSchedule.canSubmit(round, dept, today))
                .sorted(
                        java.util.Comparator.comparing(
                                InnovationRound::getStartDate,
                                java.util.Comparator.nullsLast(
                                        java.util.Comparator.naturalOrder())))
                .map(innovationMapper::toInnovationRoundResponse)
                .toList();
    }

    @Override
    @Transactional
    @CacheEvict(
            value = {"innovations", "innovation"},
            allEntries = true)
    public void deleteInnovation(String innovationId) {
        Innovation innovation =
                innovationRepository
                        .findById(innovationId)
                        .orElseThrow(() -> new AppException(ErrorCode.INNOVATION_NOT_FOUND));

        User currentUser = getCurrentUser();
        boolean isAdmin =
                currentUser.getRoles() != null
                        && currentUser.getRoles().stream()
                                .anyMatch(
                                        r ->
                                                PredefinedRole.ADMIN_ROLE.equals(r.getName())
                                                        || PredefinedRole.QUAN_TRI_VIEN_QLKH_HTQT
                                                                .equals(r.getName()));

        boolean isAuthor =
                innovation.getUser() != null
                        && Objects.equals(innovation.getUser().getId(), currentUser.getId());

        if (!isAdmin && !isAuthor) {
            throw new AppException(ErrorCode.UNAUTHORIZED);
        }

        // Tác giả chỉ được phép xóa khi sáng kiến ở trạng thái DRAFT
        if (!isAdmin
                && innovation.getStatus() != null
                && innovation.getStatus() != InnovationStatus.DRAFT) {
            throw new AppException(ErrorCode.ROLE_NOT_ALLOWED, "Sáng kiến đã nộp, không thể xoá.");
        }
        // Quản trị chỉ xóa hồ sơ chưa vào xét duyệt: Nháp/Đã nộp và chưa được gán vào hội đồng nào
        if (isAdmin
                && !isAuthor
                && (innovation.getStatus() != InnovationStatus.DRAFT
                                && innovation.getStatus() != InnovationStatus.SUBMITTED
                        || councilInnovationRepository.existsByInnovation_Id(innovationId))) {
            throw new AppException(
                    ErrorCode.ROLE_NOT_ALLOWED,
                    "Sáng kiến đã vào xét duyệt của hội đồng, không thể xóa.");
        }

        // Gỡ liên kết hội đồng nếu có
        councilInnovationRepository.deleteByInnovation_Id(innovationId);

        innovationRepository.delete(innovation);
        if (events != null)
            events.publishEvent(
                    new fit.iuh.innovation.event.AiEvents.InnovationDeleted(innovationId));
        log.info("Innovation deleted successfully: {}", innovationId);
    }

    /** Người dùng đang đăng nhập. */
    private User getCurrentUser() {
        String personalId = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository
                .findByPersonalId(personalId)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));
    }

    /** Ngày hôm nay theo quy ước lịch của {@link InnovationSchedule}. */
    private java.time.LocalDate today() {
        return InnovationSchedule.today();
    }

    /** Đợt duy nhất đang nhận hồ sơ cho khoa của người đang đăng nhập. */
    private InnovationRound getActiveRound() {
        var today = today();
        String dept = currentDepartment();
        var accepting =
                innovationRoundRepository.findAll().stream()
                        .filter(round -> InnovationSchedule.canSubmit(round, dept, today))
                        .toList();
        if (accepting.isEmpty()) throw new AppException(ErrorCode.SUBMISSION_WINDOW_CLOSED);
        if (accepting.size() > 1) throw new AppException(ErrorCode.INNOVATION_ROUND_AMBIGUOUS);
        return accepting.getFirst();
    }

    /**
     * Đợt của hồ sơ: hồ sơ đã gắn đợt thì giữ nguyên (không cho đổi sang đợt khác); hồ sơ mới thì
     * bắt buộc chọn đợt.
     */
    private InnovationRound resolveRound(InnovationRound bound, String requestedId) {
        if (bound != null) {
            if (requestedId != null
                    && !requestedId.isBlank()
                    && !requestedId.equals(bound.getId())) {
                throw new AppException(ErrorCode.INVALID_INNOVATION_ROUND);
            }
            return bound;
        }
        if (requestedId == null || requestedId.isBlank())
            throw new AppException(ErrorCode.INNOVATION_ROUND_REQUIRED);
        return innovationRoundRepository
                .findById(requestedId)
                .orElseThrow(() -> new AppException(ErrorCode.INNOVATION_ROUND_NOT_FOUND));
    }

    /**
     * Nộp bài cần đủ văn bản đã tạo cho mỗi Mẫu 1 / Mẫu 2 đang bật của đợt, và giá trị đã lưu phải
     * đủ ô bắt buộc, hợp lệ (bản nháp được lưu khi còn thiếu ô).
     */
    private void requireForms(InnovationRound round, String innovationId) {
        var documents =
                innovationId == null
                        ? List.<fit.iuh.innovation.entity.GeneratedDocument>of()
                        : generatedDocumentRepository.findByInnovationId(innovationId).stream()
                                .filter(d -> d.getFormTemplate() != null)
                                .toList();
        var required =
                formTemplateRepository
                        .findByInnovationRoundIdAndStatus(
                                round.getId(),
                                fit.iuh.innovation.entity.enums.TemplateStatus.ACTIVE)
                        .stream()
                        .filter(
                                t ->
                                        t.getTemplateType() != null
                                                && java.util.Set.of("MAU_1", "MAU_2")
                                                        .contains(
                                                                t.getTemplateType().toUpperCase()))
                        .toList();
        var missing =
                required.stream()
                        .filter(
                                t ->
                                        documents.stream()
                                                .noneMatch(
                                                        d ->
                                                                d.getFormTemplate()
                                                                        .getId()
                                                                        .equals(t.getId())))
                        .map(FormTemplate::getName)
                        .toList();
        if (!missing.isEmpty())
            throw new AppException(
                    ErrorCode.INVALID_KEY,
                    "Vui lòng hoàn thành biểu mẫu trước khi nộp: " + String.join(", ", missing));
        // bản nháp có thể lưu khi còn thiếu ô: nộp thì giá trị đã lưu phải đủ ô bắt buộc và hợp lệ
        for (FormTemplate t : required)
            for (var d : documents) {
                if (!d.getFormTemplate().getId().equals(t.getId())) continue;
                try {
                    markerDocumentService.requireComplete(d);
                } catch (fit.iuh.shared.exception.MarkerTemplateValidationException e) {
                    throw new fit.iuh.shared.exception.MarkerTemplateValidationException(
                            e.getIssues().stream()
                                    .map(issue -> t.getName() + ": " + issue)
                                    .toList());
                }
            }
    }

    /** Tác giả sửa được: bản nháp, hoặc đã nộp, chưa gán hội đồng và còn trong hạn nộp. */
    private boolean authorCanEdit(Innovation innovation) {
        if (innovation.getStatus() == InnovationStatus.DRAFT) return true;
        // "không chấm điểm" vào hội đồng vẫn là SUBMITTED: đã gán hội đồng thì khoá
        return innovation.getStatus() == InnovationStatus.SUBMITTED
                && innovation.getInnovationRound() != null
                && (innovation.getId() == null
                        || !councilInnovationRepository.existsByInnovation_Id(innovation.getId()))
                && InnovationSchedule.beforeSubmissionDeadline(
                        innovation.getInnovationRound(),
                        departmentOf(innovation.getUser()),
                        today());
    }

    @Override
    @Transactional(readOnly = true)
    public boolean canEdit(String innovationId) {
        Innovation innovation =
                innovationRepository
                        .findById(innovationId)
                        .orElseThrow(() -> new AppException(ErrorCode.INNOVATION_NOT_FOUND));
        innovationAccess.requireRead(innovation);
        return Objects.equals(innovation.getCreatedBy(), getCurrentUser().getPersonalId())
                && authorCanEdit(innovation);
    }

    @Override
    @Transactional(readOnly = true)
    public java.util.Set<String> editableSubmittedIds() {
        User currentUser = getCurrentUser();
        return innovationRepository
                .searchMyInnovations(
                        currentUser.getId(),
                        null,
                        null,
                        InnovationStatus.SUBMITTED.name(),
                        null,
                        org.springframework.data.domain.PageRequest.of(0, 100))
                .stream()
                .filter(
                        i ->
                                Objects.equals(i.getCreatedBy(), currentUser.getPersonalId())
                                        && authorCanEdit(i))
                .map(Innovation::getId)
                .collect(java.util.stream.Collectors.toSet());
    }

    /**
     * {@code action} hợp lệ: không gửi, {@code DRAFT} hoặc {@code SUBMIT} (không phân biệt hoa
     * thường).
     */
    private boolean isValidAction(String action) {
        return action == null
                || action.equalsIgnoreCase("DRAFT")
                || action.equalsIgnoreCase("SUBMIT");
    }

    /** Lưu danh sách file đính kèm khi tạo hồ sơ. */
    private void saveAttachments(
            Innovation innovation, List<InnovationAttachmentRequest> attachments) {
        if (attachments == null) return;
        for (InnovationAttachmentRequest item : attachments) {
            Attachment attachment =
                    Attachment.builder()
                            .innovation(innovation)
                            .fileName(item.fileName())
                            .pathUrl(item.pathUrl())
                            .type(parseFileType(item.type()))
                            .fileSize(item.fileSize())
                            .build();
            attachmentRepository.save(attachment);
        }
    }

    /** Lưu đồng tác giả khi tạo hồ sơ (đã kiểm tra hợp lệ). */
    private void saveCoInnovations(
            Innovation innovation, List<InnovationCoInnovationRequest> coInnovations) {
        for (var co : validCoInnovations(innovation, coInnovations)) {
            co.setInnovation(innovation);
            innovation.getCoInnovation().add(co);
            coInnovationRepository.save(co);
        }
    }

    /**
     * Cập nhật danh sách đồng tác giả tại chỗ: người ở lại giữ nguyên bản ghi (và id), nhờ đó các
     * dòng Mẫu 1 Bảng 2 tác giả đã điền cho người đó (gắn theo id đồng tác giả) không mất ở các lần
     * lưu sau.
     */
    private void syncCoInnovations(
            Innovation innovation, List<InnovationCoInnovationRequest> coInnovations) {
        var wanted = validCoInnovations(innovation, coInnovations);
        var remaining = new ArrayList<>(innovation.getCoInnovation());
        var keep = new java.util.HashSet<CoInnovation>();
        for (var next : wanted) {
            var same =
                    remaining.stream()
                            .filter(old -> sameCoAuthor(old, next))
                            .findFirst()
                            .orElse(null);
            if (same == null) {
                next.setInnovation(innovation);
                innovation.getCoInnovation().add(next);
                coInnovationRepository.save(next);
                keep.add(next);
            } else {
                remaining.remove(same);
                same.setUser(next.getUser());
                same.setCoInnovatorFullName(next.getCoInnovatorFullName());
                same.setCoInnovatorDepartmentName(next.getCoInnovatorDepartmentName());
                same.setContactInfo(next.getContactInfo());
                same.setSortOrder(next.getSortOrder());
                keep.add(same);
            }
        }
        innovation.getCoInnovation().removeIf(co -> !keep.contains(co));
    }

    /**
     * Cùng một đồng tác giả: cùng tài khoản; người ngoài hệ thống (không tài khoản) thì so họ tên.
     */
    private static boolean sameCoAuthor(CoInnovation old, CoInnovation next) {
        if (old.getUser() != null || next.getUser() != null)
            return old.getUser() != null
                    && next.getUser() != null
                    && Objects.equals(old.getUser().getId(), next.getUser().getId());
        return old.getCoInnovatorFullName() != null
                && old.getCoInnovatorFullName()
                        .trim()
                        .equalsIgnoreCase(next.getCoInnovatorFullName());
    }

    /**
     * Kiểm tra và dựng danh sách đồng tác giả: tối đa 100 người; người có tài khoản không bị khóa,
     * không trùng, không phải tác giả chính; họ tên bắt buộc; các trường tối đa 255 ký tự.
     */
    private List<CoInnovation> validCoInnovations(
            Innovation innovation, List<InnovationCoInnovationRequest> coInnovations) {
        if (coInnovations == null) return List.of();
        if (coInnovations.size() > 100)
            throw new fit.iuh.shared.exception.MarkerTemplateValidationException(
                    "Tối đa 100 đồng tác giả.");
        var seen = new java.util.HashSet<String>();
        var out = new ArrayList<CoInnovation>();
        for (var item : coInnovations) {
            if (item == null)
                throw new fit.iuh.shared.exception.MarkerTemplateValidationException(
                        "Đồng tác giả không hợp lệ.");
            User linked =
                    item.userId() == null || item.userId().isBlank()
                            ? null
                            : userRepository
                                    .findById(item.userId())
                                    .orElseThrow(
                                            () -> new AppException(ErrorCode.USER_NOT_EXISTED));
            if (linked != null
                    && (linked.isDisabled()
                            || innovation.getUser() != null
                                    && linked.getId().equals(innovation.getUser().getId())
                            || !seen.add(linked.getId())))
                throw new fit.iuh.shared.exception.MarkerTemplateValidationException(
                        "Đồng tác giả trùng, bị khóa hoặc là tác giả chính.");
            String name = linked == null ? item.coInnovatorFullName() : linked.getFullName();
            if (name == null || name.isBlank() || name.length() > 255)
                throw new fit.iuh.shared.exception.MarkerTemplateValidationException(
                        "Vui lòng nhập họ tên đồng tác giả, tối đa 255 ký tự.");
            String department =
                    linked == null
                            ? item.coInnovatorDepartmentName()
                            : linked.getDepartment() == null
                                    ? null
                                    : linked.getDepartment().getDepartmentName();
            if (department != null && department.length() > 255
                    || item.contactInfo() != null && item.contactInfo().length() > 255)
                throw new fit.iuh.shared.exception.MarkerTemplateValidationException(
                        "Thông tin đồng tác giả quá dài.");
            out.add(
                    CoInnovation.builder()
                            .user(linked)
                            .coInnovatorFullName(name.trim())
                            .coInnovatorDepartmentName(department)
                            .contactInfo(item.contactInfo())
                            .sortOrder(out.size())
                            .build());
        }
        return out;
    }

    /** Loại file đính kèm từ chuỗi (không phân biệt hoa thường); không nhận ra thì null. */
    private FileTypeEnum parseFileType(String type) {
        if (type == null) return null;
        try {
            return FileTypeEnum.valueOf(type.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
