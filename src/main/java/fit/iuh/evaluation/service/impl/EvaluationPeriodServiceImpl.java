package fit.iuh.evaluation.service.impl;

import fit.iuh.shared.util.JsonUtils;
import fit.iuh.evaluation.dto.CreatePeriodRequest;
import fit.iuh.evaluation.dto.EndStageEarlyRequestDto;
import fit.iuh.evaluation.dto.PeriodResponseDto;
import fit.iuh.evaluation.dto.UpdatePeriodRequestDto;
import fit.iuh.evaluation.engine.dto.RuleSetConfigSnapshot;
import fit.iuh.evaluation.entity.EvaluationPeriod;
import fit.iuh.evaluation.entity.RuleSet;
import fit.iuh.evaluation.entity.enums.PeriodStatus;
import fit.iuh.evaluation.policy.DossierWindowPolicy;
import fit.iuh.evaluation.repository.EvaluationPeriodRepository;
import fit.iuh.evaluation.repository.RuleSetRepository;
import fit.iuh.evaluation.service.EvaluationPeriodService;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.Date;
import java.util.List;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Slf4j
public class EvaluationPeriodServiceImpl implements EvaluationPeriodService {

    EvaluationPeriodRepository periodRepository;
    /** Phát thông báo mở đợt / gia hạn (field injection để không đổi constructor dùng trong test). */
    @lombok.experimental.NonFinal
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    org.springframework.context.ApplicationEventPublisher eventPublisher;
    RuleSetRepository ruleSetRepository;
    ObjectMapper objectMapper = new ObjectMapper();

    @Override
    @Transactional(readOnly = true)
    public EvaluationPeriod getActivePeriod() {
        return periodRepository.findFirstByStatusOrderByStartDateDesc(PeriodStatus.OPEN)
                .orElseThrow(() -> new AppException(ErrorCode.PERIOD_NOT_FOUND, "Không có đợt đánh giá nào đang mở"));
    }

    @Override
    @Transactional(readOnly = true)
    public EvaluationPeriod getPeriodById(String id) {
        return periodRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.PERIOD_NOT_FOUND));
    }

    @Override
    @Transactional(readOnly = true)
    public fit.iuh.shared.dto.response.PageResponse<PeriodResponseDto> searchPeriods(String keyword, PeriodStatus status, int page, int size) {
        List<PeriodStatus> statuses = status == null ? List.of(PeriodStatus.values())
                : status == PeriodStatus.CLOSED ? List.of(PeriodStatus.CLOSED, PeriodStatus.ARCHIVED) : List.of(status);
        var pageable = org.springframework.data.domain.PageRequest.of(Math.max(0, page), Math.clamp(size, 1, 100),
                org.springframework.data.domain.Sort.by(org.springframework.data.domain.Sort.Order.desc("createdAt").nullsLast(),
                        org.springframework.data.domain.Sort.Order.desc("startDate")));
        var result = periodRepository.search(status == null, statuses, keyword == null ? "" : keyword.trim(), pageable);
        return fit.iuh.shared.dto.response.PageResponse.from(result.map(this::toResponseDto));
    }

    @Override
    @Transactional(readOnly = true)
    public List<PeriodResponseDto> getAllPeriods() {
        return periodRepository.findAll().stream()
                .map(this::toResponseDto)
                .toList();
    }

    @Override
    @Transactional
    public PeriodResponseDto createPeriod(CreatePeriodRequest request, String actorId) {
        String academicYear = normalizeAcademicYear(request.getAcademicYear());
        if (periodRepository.existsByAcademicYear(academicYear)) {
            throw new AppException(ErrorCode.PERIOD_ACADEMIC_YEAR_EXISTED, "Năm học này đã có đợt đánh giá tồn tại trên hệ thống, vui lòng kiểm tra lại");
        }

        validateMilestones(academicYear, request.getRatingDeadline(), request.getStartDate(), request.getPersonalDeadline(),
                request.getReviewDeadline(), request.getUnitDeadline(), request.getEndDate());
        requireNotPast(request.getRatingDeadline(), request.getStartDate(), request.getPersonalDeadline(),
                request.getReviewDeadline(), request.getUnitDeadline(), request.getEndDate());
        requireGuidance(request.getGuidanceDocNumber(), request.getGuidanceDocDate());

        EvaluationPeriod period = EvaluationPeriod.builder()
                .academicYear(academicYear)
                .name(request.getName())
                .ratingDeadline(request.getRatingDeadline())
                .guidanceDocNumber(blankToNull(request.getGuidanceDocNumber()))
                .guidanceDocDate(request.getGuidanceDocDate())
                .startDate(request.getStartDate())
                .personalDeadline(request.getPersonalDeadline())
                .reviewDeadline(request.getReviewDeadline())
                .unitDeadline(request.getUnitDeadline())
                .endDate(request.getEndDate())
                .status(PeriodStatus.DRAFT) // admin reviews deadlines, then opens explicitly
                .build();

        EvaluationPeriod saved = periodRepository.save(period);

        // Khởi tạo RuleSet CV882 mặc định cho đợt đánh giá này
        try {
            RuleSetConfigSnapshot defaultRules = RuleSetConfigSnapshot.defaultCv882();
            String paramsJson = objectMapper.writeValueAsString(defaultRules);
            RuleSet ruleSet = RuleSet.builder()
                    .period(saved)
                    .ruleVersion("CV882-V1")
                    .parametersJson(paramsJson)
                    .description("Quy tắc xét thi đua chuẩn CV 882 khởi tạo tự động")
                    .isActive(true)
                    .createdBy(actorId)
                    .build();
            ruleSetRepository.save(ruleSet);
        } catch (Exception e) {
            log.warn("Không thể serialize RuleSet mặc định: {}", e.getMessage());
        }

        return toResponseDto(saved);
    }

    @Override
    @Transactional
    public PeriodResponseDto updatePeriodStatus(String periodId, PeriodStatus status, String actorId) {
        EvaluationPeriod period = getPeriodById(periodId);
        changeStatus(period, status);
        EvaluationPeriod updated = periodRepository.save(period);
        return toResponseDto(updated);
    }

    /**
     * Vòng đời đợt (PHASE-11): Nháp → Chuẩn bị (phát hành: thư ký nạp điểm tháng) → Đang mở (tự động lúc 00:00 ngày bắt đầu)
     * → Đóng → Lưu trữ; Đóng → Mở để mở lại khi hôm nay còn trong [bắt đầu, kết thúc]. Chỉ một đợt Chuẩn bị / Đang mở.
     */
    void changeStatus(EvaluationPeriod period, PeriodStatus target) {
        if (target == null) throw new AppException(ErrorCode.PERIOD_STATUS_INVALID, "Thiếu trạng thái đích.");
        PeriodStatus from = period.getStatus();
        if (from == target) return;
        boolean allowed = switch (from) {
            case DRAFT -> target == PeriodStatus.PREPARING;
            case PREPARING -> false; // tự mở vào ngày bắt đầu
            case OPEN -> target == PeriodStatus.CLOSED;
            case CLOSED -> target == PeriodStatus.OPEN || target == PeriodStatus.ARCHIVED;
            case ARCHIVED -> false;
        };
        if (!allowed) {
            throw new AppException(ErrorCode.PERIOD_STATUS_INVALID, from == PeriodStatus.PREPARING
                    ? "Đợt đang chuẩn bị sẽ tự mở vào ngày bắt đầu."
                    : "Không thể chuyển đợt từ " + from + " sang " + target + " (Nháp → Phát hành → Mở → Đóng → Lưu trữ; Đóng → Mở để mở lại).");
        }
        if (target == PeriodStatus.PREPARING) {
            validateMilestones(period.getAcademicYear(), period.getRatingDeadline(), period.getStartDate(), period.getPersonalDeadline(),
                    DossierWindowPolicy.reviewDeadline(period), period.getUnitDeadline(), period.getEndDate());
            if (!period.getRatingDeadline().after(new Date()))
                throw new AppException(ErrorCode.INVALID_REQUEST, "Hạn nạp điểm tháng đã qua — sửa mốc trước khi phát hành.");
            requireNoOtherActive(period);
            period.setStatus(target);
            notifySecretaries(period, "Nạp điểm xếp loại tháng: " + period.getName(), "RATING_IMPORT:" + period.getId());
            return;
        }
        if (target == PeriodStatus.OPEN) {
            requireWithinPeriod(period);
            requireNoOtherActive(period);
        }
        period.setStatus(target);
        if (target == PeriodStatus.OPEN) notifyStaff(period, "Đợt đánh giá được mở lại: " + period.getName(), null);
    }

    /** 00:00 mỗi ngày (và khi khởi động): đợt Chuẩn bị tới ngày bắt đầu → Đang mở, báo mọi viên chức một lần. */
    @org.springframework.scheduling.annotation.Scheduled(cron = "0 0 0 * * *", zone = "Asia/Ho_Chi_Minh")
    @org.springframework.context.event.EventListener(org.springframework.boot.context.event.ApplicationReadyEvent.class)
    @Transactional
    public void activateDuePeriods() {
        Date now = new Date();
        for (EvaluationPeriod p : periodRepository.findByStatus(PeriodStatus.PREPARING)) {
            if (p.getStartDate() == null || p.getStartDate().after(now)) continue;
            p.setStatus(PeriodStatus.OPEN);
            periodRepository.save(p);
            notifyStaff(p, "Đã mở đợt đánh giá: " + p.getName(), "PERIOD_OPENED:" + p.getId());
            log.info("Đợt {} tới ngày bắt đầu → Đang mở.", p.getAcademicYear());
        }
    }

    /** Thư ký các đơn vị (và quản trị khoa) được yêu cầu nạp điểm tháng trước hạn. */
    private void notifySecretaries(EvaluationPeriod period, String title, String dedupKey) {
        if (eventPublisher == null) return;
        String deadline = period.getRatingDeadline() == null ? "" : " trước "
                + new java.text.SimpleDateFormat("HH:mm dd/MM/yyyy").format(period.getRatingDeadline());
        String y = period.getAcademicYear();
        String content = "Nạp điểm xếp loại tháng T8/" + y.substring(0, 4) + " – T7/" + y.substring(5) + " của đơn vị" + deadline
                + " để Phòng TC-HC duyệt.";
        for (String role : List.of("THU_KY", "THU_KY_DON_VI", "QUAN_TRI_VIEN_KHOA")) {
            eventPublisher.publishEvent(fit.iuh.evaluation.event.NotifyEvent.to(fit.iuh.evaluation.event.NotifyEvent.Audience.ROLE,
                    role, "RATING_IMPORT_REQUESTED", title, content, "/evaluation/monthly-ratings", dedupKey));
        }
    }

    /** Báo cho mọi viên chức thuộc diện đánh giá: đợt mở / gia hạn, kèm hạn nộp cá nhân. */
    private void notifyStaff(EvaluationPeriod period, String title, String dedupKey) {
        if (eventPublisher == null) return;
        String deadline = period.getPersonalDeadline() == null ? "" : " Hạn nộp hồ sơ cá nhân: "
                + new java.text.SimpleDateFormat("HH:mm dd/MM/yyyy").format(period.getPersonalDeadline()) + ".";
        eventPublisher.publishEvent(fit.iuh.evaluation.event.NotifyEvent.to(fit.iuh.evaluation.event.NotifyEvent.Audience.EVALUATED_STAFF,
                null, "PERIOD_OPENED", title, "Vui lòng kê khai và nộp hồ sơ tự đánh giá." + deadline,
                "/evaluation/my-dossier", dedupKey));
    }

    /** "2026 - 2027" → "2026-2027"; bắt buộc dạng YYYY-YYYY với năm sau = năm trước + 1. */
    static String normalizeAcademicYear(String raw) {
        String y = raw == null ? "" : raw.replaceAll("\\s+", "");
        var m = java.util.regex.Pattern.compile("^(\\d{4})-(\\d{4})$").matcher(y);
        if (!m.matches() || Integer.parseInt(m.group(2)) != Integer.parseInt(m.group(1)) + 1) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Năm học phải có dạng YYYY-YYYY liên tiếp, ví dụ 2026-2027.");
        }
        return y;
    }

    /** Mở / mở lại: hôm nay phải nằm trong [ngày bắt đầu, ngày kết thúc] của đợt. */
    private void requireWithinPeriod(EvaluationPeriod period) {
        Date now = new Date();
        if (period.getStartDate() != null && period.getStartDate().after(now) || period.getEndDate() != null && period.getEndDate().before(now)) {
            throw new AppException(ErrorCode.PERIOD_STATUS_INVALID, "Chỉ mở đợt khi hôm nay nằm trong thời gian của đợt ("
                    + DossierWindowPolicy.format(period.getStartDate()) + " – " + DossierWindowPolicy.format(period.getEndDate()) + ").");
        }
    }

    /** Chỉ một đợt Chuẩn bị hoặc Đang mở tại một thời điểm. */
    private void requireNoOtherActive(EvaluationPeriod period) {
        if (periodRepository.existsByStatusAndIdNot(PeriodStatus.OPEN, period.getId())
                || periodRepository.existsByStatusAndIdNot(PeriodStatus.PREPARING, period.getId())) {
            throw new AppException(ErrorCode.PERIOD_ALREADY_OPEN,
                    "Đang có một đợt đánh giá khác đang chuẩn bị hoặc đang mở. Đóng đợt đó trước.");
        }
    }

    private static final java.util.Set<String> STAGES = java.util.Set.of("STAGE_1_INDIVIDUAL", "STAGE_2_PARTY_REVIEW",
            "STAGE_3_UNIT_MEETING", "STAGE_4_COUNCIL_APPRAISAL", "STAGE_5_DECISION_ARCHIVE");

    private static final long DAY = 24L * 3600 * 1000;

    /**
     * Điều phối giai đoạn (kết thúc sớm / mở lại / nhảy giai đoạn). Mỗi thao tác dời các mốc hạn sao cho
     * thứ tự personalDeadline &lt; reviewDeadline &lt; unitDeadline &lt; endDate luôn đúng — các mốc hạn quyết định
     * khóa / mở thao tác (xem {@link DossierWindowPolicy}); activeStage chỉ để hiển thị.
     */
    @Override
    @Transactional
    public PeriodResponseDto endStageEarly(String periodId, EndStageEarlyRequestDto request, String actorId) {
        EvaluationPeriod period = getPeriodById(periodId);
        // CHỈ DÙNG KHI TEST (xoá khi lên production): bỏ qua kiểm tra ngày của đợt (PHASE-11 quyết định B)
        if (period.getStatus() == PeriodStatus.ARCHIVED || period.getStatus() == PeriodStatus.DRAFT) {
            throw new AppException(ErrorCode.PERIOD_STATUS_INVALID,
                    "Chỉ điều phối giai đoạn cho đợt đã phát hành (đợt nháp: phát hành trước; đợt lưu trữ: không sửa).");
        }
        boolean wasPreparing = period.getStatus() == PeriodStatus.PREPARING;
        if (request != null && request.getTargetStage() != null && !request.getTargetStage().isBlank()
                && !STAGES.contains(request.getTargetStage().trim())) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Giai đoạn không hợp lệ: " + request.getTargetStage());
        }
        long now = System.currentTimeMillis();
        String stage = request != null && request.getStage() != null ? request.getStage().trim() : "";
        String action = request != null && request.getAction() != null ? request.getAction().trim() : "END_STAGE";
        String targetStage = request != null && request.getTargetStage() != null ? request.getTargetStage().trim() : null;

        if ("REOPEN_STAGE".equalsIgnoreCase(action) || stage.startsWith("REOPEN")) {
            if ("STAGE_1_INDIVIDUAL".equalsIgnoreCase(stage) || "REOPEN_STAGE_1".equalsIgnoreCase(stage)) {
                // Mở lại GĐ 1: gia hạn hạn nộp cá nhân 7 ngày tính từ bây giờ
                moveToStage(period, "STAGE_1_INDIVIDUAL", now, now + 7 * DAY);
                notifyStaff(period, "Gia hạn kê khai hồ sơ tự đánh giá: " + period.getName(), null);
            } else if ("STAGE_2_PARTY_REVIEW".equalsIgnoreCase(stage) || "REOPEN_STAGE_2".equalsIgnoreCase(stage)) {
                // Mở lại GĐ 2: gia hạn hạn duyệt hồ sơ 5 ngày (mở lại danh sách bình xét)
                moveToStage(period, "STAGE_2_PARTY_REVIEW", now, now + 5 * DAY);
            } else if ("STAGE_3_UNIT_MEETING".equalsIgnoreCase(stage) || "REOPEN_STAGE_3".equalsIgnoreCase(stage)) {
                // Mở lại GĐ 3: gia hạn hạn nộp đơn vị 7 ngày
                moveToStage(period, "STAGE_3_UNIT_MEETING", now, now + 7 * DAY);
            }
        } else if ("FAST_FORWARD".equalsIgnoreCase(action) && targetStage != null && !targetStage.isBlank()) {
            moveToStage(period, targetStage, now, now + 7 * DAY);
        } else {
            // Kết thúc sớm giai đoạn được chỉ định (mặc định: giai đoạn đang chạy) và chuyển sang giai đoạn kế tiếp
            String current = stage.startsWith("STAGE_") || "CLOSE_PERIOD".equals(stage) ? stage
                    : (period.getActiveStage() != null ? period.getActiveStage() : "STAGE_1_INDIVIDUAL");
            switch (current) {
                case "STAGE_1_INDIVIDUAL" -> moveToStage(period, "STAGE_2_PARTY_REVIEW", now, now + 5 * DAY);       // chốt hạn cá nhân
                case "STAGE_2_PARTY_REVIEW" -> moveToStage(period, "STAGE_3_UNIT_MEETING", now, now + 7 * DAY);     // chốt danh sách bình xét
                case "STAGE_3_UNIT_MEETING" -> moveToStage(period, "STAGE_4_COUNCIL_APPRAISAL", now, now + 10 * DAY); // chốt hạn đơn vị
                default -> moveToStage(period, "STAGE_5_DECISION_ARCHIVE", now, now);                             // chốt toàn bộ đợt
            }
        }

        // Mở lại / nhảy giai đoạn có thể đưa đợt về OPEN: vẫn chỉ được một đợt mở
        if (period.getStatus() == PeriodStatus.OPEN) requireNoOtherActive(period);
        EvaluationPeriod updated = periodRepository.save(period);
        if (wasPreparing && updated.getStatus() == PeriodStatus.OPEN)
            notifyStaff(updated, "Đã mở đợt đánh giá: " + updated.getName(), "PERIOD_OPENED:" + updated.getId());
        return toResponseDto(updated);
    }

    /**
     * Đưa đợt về giai đoạn {@code target}: mốc của các giai đoạn trước đặt về quá khứ (đã chốt), mốc kết thúc của
     * giai đoạn đích = {@code stageEnd}, các mốc sau được đẩy lùi khi cần để giữ thứ tự.
     */
    static void moveToStage(EvaluationPeriod p, String target, long now, long stageEnd) {
        // Mốc theo thứ tự: personal(0) < review(1) < unit(2) < end(3); giai đoạn i+1 kết thúc tại mốc i.
        int idx = switch (target) {
            case "STAGE_1_INDIVIDUAL" -> 0;
            case "STAGE_2_PARTY_REVIEW" -> 1;
            case "STAGE_3_UNIT_MEETING" -> 2;
            case "STAGE_4_COUNCIL_APPRAISAL" -> 3;
            default -> 4;
        };
        long[] m = {
                time(p.getPersonalDeadline()), time(DossierWindowPolicy.reviewDeadline(p)),
                time(p.getUnitDeadline()), time(p.getEndDate())
        };
        for (int i = 0; i < m.length; i++) {
            if (i < idx) {
                // đã chốt: giữ mốc thật nếu đã qua, nếu chưa qua thì chốt ngay bây giờ
                if (m[i] == 0 || m[i] >= now) m[i] = now - (idx - i) * 1000L;
                if (i > 0 && m[i] <= m[i - 1]) m[i] = m[i - 1] + 1;
            } else if (i == idx) {
                m[i] = stageEnd;                  // hạn của giai đoạn đích
            } else if (m[i] <= m[i - 1]) {
                m[i] = m[i - 1] + 3 * DAY;        // giữ thứ tự các mốc sau
            }
        }
        p.setPersonalDeadline(new Date(m[0]));
        p.setReviewDeadline(new Date(m[1]));
        p.setUnitDeadline(new Date(m[2]));
        p.setEndDate(new Date(m[3]));
        if (p.getStartDate() != null && p.getStartDate().getTime() >= m[0]) {
            p.setStartDate(new Date(Math.min(now, m[0]) - DAY));
        }
        // hạn nạp điểm luôn trước ngày bắt đầu
        if (p.getRatingDeadline() != null && p.getStartDate() != null && !p.getRatingDeadline().before(p.getStartDate())) {
            p.setRatingDeadline(new Date(p.getStartDate().getTime() - 3600_000L));
        }
        p.setActiveStage(idx == 4 ? "STAGE_5_DECISION_ARCHIVE" : target);
        p.setStatus(idx == 4 ? PeriodStatus.CLOSED : PeriodStatus.OPEN);
    }

    private static long time(Date d) {
        return d != null ? d.getTime() : 0L;
    }

    @Override
    @Transactional
    public PeriodResponseDto updatePeriod(String periodId, UpdatePeriodRequestDto request, String actorId) {
        EvaluationPeriod period = getPeriodById(periodId);
        PeriodStatus status = period.getStatus();
        if (status == PeriodStatus.CLOSED || status == PeriodStatus.ARCHIVED) {
            throw new AppException(ErrorCode.PERIOD_STATUS_INVALID, "Đợt đã đóng / lưu trữ — không sửa được.");
        }
        // Đã phát hành (Chuẩn bị / Đang mở): chỉ gia hạn — dời mốc về sau, không kéo về trước
        boolean extendOnly = status != PeriodStatus.DRAFT;
        if (extendOnly && request.getStartDate() != null && status == PeriodStatus.OPEN
                && !request.getStartDate().equals(period.getStartDate())) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Đợt đã mở — không đổi ngày bắt đầu.");
        }
        Date oldRating = period.getRatingDeadline(), oldPersonal = period.getPersonalDeadline();
        long[] before = milestonesOf(period);
        String oldYear = period.getAcademicYear();
        Date[] oldDates = {period.getRatingDeadline(), period.getStartDate(), period.getPersonalDeadline(),
                DossierWindowPolicy.reviewDeadline(period), period.getUnitDeadline(), period.getEndDate()};
        // Năm học, tên đợt, công văn: chỉ sửa khi còn Nháp; đã phát hành thì chỉ còn gia hạn / kết thúc sớm
        boolean infoChanged = changed(request.getAcademicYear(), period.getAcademicYear())
                || changed(request.getName(), period.getName())
                || changed(request.getGuidanceDocNumber(), period.getGuidanceDocNumber())
                || request.getGuidanceDocDate() != null && !sameTime(request.getGuidanceDocDate(), period.getGuidanceDocDate());
        if (extendOnly && infoChanged)
            throw new AppException(ErrorCode.INVALID_REQUEST, "Đợt đã phát hành — không sửa năm học, tên đợt, công văn (chỉ gia hạn các mốc).");
        if (!extendOnly) {
            if (changed(request.getAcademicYear(), period.getAcademicYear())) {
                String year = normalizeAcademicYear(request.getAcademicYear());
                if (periodRepository.existsByAcademicYearAndIdNot(year, period.getId()))
                    throw new AppException(ErrorCode.PERIOD_ACADEMIC_YEAR_EXISTED, "Năm học này đã có đợt đánh giá khác.");
                period.setAcademicYear(year);
            }
            if (request.getName() != null && !request.getName().isBlank()) period.setName(request.getName().trim());
            if (request.getGuidanceDocNumber() != null) period.setGuidanceDocNumber(blankToNull(request.getGuidanceDocNumber()));
            if (request.getGuidanceDocDate() != null) period.setGuidanceDocDate(request.getGuidanceDocDate());
            requireGuidance(period.getGuidanceDocNumber(), period.getGuidanceDocDate());
        }
        period.setRatingDeadline(milestone("Hạn nạp điểm tháng", period.getRatingDeadline(), request.getRatingDeadline(), extendOnly));
        period.setStartDate(milestone("Ngày bắt đầu", period.getStartDate(), request.getStartDate(), extendOnly));
        period.setPersonalDeadline(milestone("Hạn nộp hồ sơ cá nhân", period.getPersonalDeadline(), request.getPersonalDeadline(), extendOnly));
        period.setReviewDeadline(milestone("Hạn duyệt hồ sơ", DossierWindowPolicy.reviewDeadline(period), request.getReviewDeadline(), extendOnly));
        period.setUnitDeadline(milestone("Hạn nộp hồ sơ đơn vị", period.getUnitDeadline(), request.getUnitDeadline(), extendOnly));
        period.setEndDate(milestone("Ngày kết thúc", period.getEndDate(), request.getEndDate(), extendOnly));
        // chỉ sửa tên / công văn hướng dẫn thì không kiểm lại các mốc (đợt mở bằng công cụ điều phối có thể lệch mốc)
        boolean milestonesChanged = !java.util.Arrays.equals(before, milestonesOf(period));
        if (milestonesChanged || !period.getAcademicYear().equals(oldYear))
            validateMilestones(period.getAcademicYear(), period.getRatingDeadline(), period.getStartDate(), period.getPersonalDeadline(),
                    DossierWindowPolicy.reviewDeadline(period), period.getUnitDeadline(), period.getEndDate());
        // đợt nháp: mốc nhập mới không được trước hôm nay (đợt đã phát hành chỉ được lùi nên luôn hợp lệ)
        if (!extendOnly && milestonesChanged) {
            Date[] requested = {request.getRatingDeadline(), request.getStartDate(), request.getPersonalDeadline(),
                    request.getReviewDeadline(), request.getUnitDeadline(), request.getEndDate()};
            for (int i = 0; i < requested.length; i++)
                if (!sameTime(requested[i], oldDates[i])) requireNotPast(requested[i]);
        }
        if (request.getStatus() != null) {
            changeStatus(period, request.getStatus());
        }
        if (request.getActiveStage() != null && !request.getActiveStage().isBlank()) {
            if (!STAGES.contains(request.getActiveStage())) {
                throw new AppException(ErrorCode.INVALID_REQUEST, "Giai đoạn không hợp lệ: " + request.getActiveStage());
            }
            period.setActiveStage(request.getActiveStage());
        }

        EvaluationPeriod updated = periodRepository.save(period);
        if (status == PeriodStatus.PREPARING && !sameTime(oldRating, updated.getRatingDeadline()))
            notifySecretaries(updated, "Gia hạn nạp điểm tháng: " + updated.getName(), null);
        if (status == PeriodStatus.OPEN && !sameTime(oldPersonal, updated.getPersonalDeadline()))
            notifyStaff(updated, "Gia hạn kê khai hồ sơ tự đánh giá: " + updated.getName(), null);
        return toResponseDto(updated);
    }

    private static boolean changed(String requested, String current) {
        return requested != null && !requested.isBlank() && !requested.trim().equals(current == null ? "" : current.trim());
    }

    private static java.time.ZoneId vn() { return java.time.ZoneId.of("Asia/Ho_Chi_Minh"); }

    /** Mốc thời gian chỉ được từ hôm nay trở đi (theo ngày, giờ Việt Nam); mốc không gửi lên thì bỏ qua. */
    static void requireNotPast(Date... dates) {
        Date today = Date.from(java.time.LocalDate.now(vn()).atStartOfDay(vn()).toInstant());
        for (Date d : dates)
            if (d != null && d.before(today))
                throw new AppException(ErrorCode.INVALID_REQUEST, "Các mốc thời gian phải từ hôm nay trở đi.");
    }

    /** Số và ngày công văn hướng dẫn bắt buộc (điền Tờ trình — Mẫu 01); ngày công văn không sau hôm nay. */
    static void requireGuidance(String number, Date date) {
        if (number == null || number.isBlank() || date == null)
            throw new AppException(ErrorCode.INVALID_REQUEST, "Nhập số và ngày công văn hướng dẫn của Trường.");
        if (date.toInstant().atZone(vn()).toLocalDate().isAfter(java.time.LocalDate.now(vn())))
            throw new AppException(ErrorCode.INVALID_REQUEST, "Ngày công văn không được sau hôm nay.");
    }

    private static Date milestone(String label, Date current, Date requested, boolean extendOnly) {
        if (requested == null) return current;
        if (extendOnly && current != null && requested.before(current)) {
            throw new AppException(ErrorCode.INVALID_REQUEST, label + ": đợt đã phát hành chỉ được gia hạn (dời về sau), không kéo về trước.");
        }
        return requested;
    }

    /**
     * Mốc đợt (PHASE-11): đủ 6 mốc; hạn nạp điểm &lt; bắt đầu &lt; hạn cá nhân &lt; hạn duyệt &lt; hạn đơn vị ≤ kết thúc.
     * Các mốc tới hạn đơn vị nằm trong 01/01 – 31/07 của năm thứ hai (bình xét không quá tháng 7); kết thúc ≤ 31/12 năm thứ hai
     * (Hội đồng Trường, quyết định có thể sang tháng 8–9 — quyết định A).
     */
    static void validateMilestones(String academicYear, Date rating, Date start, Date personal, Date review, Date unit, Date end) {
        java.util.List<String> missing = new java.util.ArrayList<>();
        if (rating == null) missing.add("hạn nạp điểm tháng");
        if (start == null) missing.add("ngày bắt đầu");
        if (personal == null) missing.add("hạn nộp hồ sơ cá nhân");
        if (review == null) missing.add("hạn duyệt hồ sơ");
        if (unit == null) missing.add("hạn nộp hồ sơ đơn vị");
        if (end == null) missing.add("ngày kết thúc");
        if (!missing.isEmpty()) throw new AppException(ErrorCode.INVALID_REQUEST, "Thiếu mốc: " + String.join(", ", missing) + ".");
        if (!start.after(rating)) throw new AppException(ErrorCode.INVALID_REQUEST, "Hạn nạp điểm tháng phải trước ngày bắt đầu");
        validateMilestoneOrder(start, personal, review, unit, end);
        int y2 = Integer.parseInt(normalizeAcademicYear(academicYear).substring(5));
        var zone = java.time.ZoneId.of("Asia/Ho_Chi_Minh");
        Date from = Date.from(java.time.LocalDate.of(y2, 1, 1).atStartOfDay(zone).toInstant());
        Date julyEnd = Date.from(java.time.LocalDate.of(y2, 8, 1).atStartOfDay(zone).toInstant());
        Date yearEnd = Date.from(java.time.LocalDate.of(y2 + 1, 1, 1).atStartOfDay(zone).toInstant());
        for (Date d : List.of(rating, start, personal, review, unit)) {
            if (d.before(from) || !d.before(julyEnd)) throw new AppException(ErrorCode.INVALID_REQUEST,
                    "Các mốc từ hạn nạp điểm tới hạn nộp đơn vị phải trong 01/01/" + y2 + " – 31/07/" + y2 + " (bình xét không quá tháng 7).");
        }
        if (!end.before(yearEnd)) throw new AppException(ErrorCode.INVALID_REQUEST, "Ngày kết thúc phải trong năm " + y2 + ".");
    }

    /** Bắt đầu &lt; Hạn cá nhân &lt; Hạn duyệt hồ sơ &lt; Hạn đơn vị ≤ Kết thúc. */
    static void validateMilestoneOrder(Date start, Date personal, Date review, Date unit, Date end) {
        if (start != null && personal != null && !personal.after(start)) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Hạn nộp hồ sơ cá nhân phải sau ngày bắt đầu");
        }
        if (personal != null && review != null && !review.after(personal)) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Hạn duyệt hồ sơ phải sau hạn nộp hồ sơ cá nhân");
        }
        if (review != null && unit != null && !unit.after(review)) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Hạn nộp hồ sơ đơn vị phải sau hạn duyệt hồ sơ (cần thời gian họp bình xét)");
        }
        if (unit != null && end != null && end.before(unit)) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Ngày kết thúc phải sau hạn nộp hồ sơ đơn vị");
        }
        if (start != null && end != null && end.before(start)) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Ngày kết thúc phải sau ngày bắt đầu");
        }
    }

    private PeriodResponseDto toResponseDto(EvaluationPeriod p) {
        // Giai đoạn luôn tính từ mốc hạn (mốc mới là thứ khoá / mở thao tác) — không dùng giá trị đã lưu (P-C)
        String stage = p.getStatus() == PeriodStatus.DRAFT ? null : p.getStatus() == PeriodStatus.PREPARING ? "STAGE_0_PREPARING" : "";
        if (stage != null && stage.isBlank()) {
            Date now = new Date();
            Date review = DossierWindowPolicy.reviewDeadline(p);
            if (p.getStatus() == PeriodStatus.CLOSED || p.getStatus() == PeriodStatus.ARCHIVED) {
                stage = "STAGE_5_DECISION_ARCHIVE";
            } else if (p.getPersonalDeadline() != null && now.before(p.getPersonalDeadline())) {
                stage = "STAGE_1_INDIVIDUAL";
            } else if (review != null && now.before(review)) {
                stage = "STAGE_2_PARTY_REVIEW";
            } else if (p.getUnitDeadline() != null && now.before(p.getUnitDeadline())) {
                stage = "STAGE_3_UNIT_MEETING";
            } else {
                stage = "STAGE_4_COUNCIL_APPRAISAL";
            }
        }

        return PeriodResponseDto.builder()
                .id(p.getId())
                .academicYear(p.getAcademicYear())
                .name(p.getName())
                .ratingDeadline(p.getRatingDeadline())
                .guidanceDocNumber(p.getGuidanceDocNumber())
                .guidanceDocDate(p.getGuidanceDocDate())
                .startDate(p.getStartDate())
                .personalDeadline(p.getPersonalDeadline())
                .reviewDeadline(DossierWindowPolicy.reviewDeadline(p))
                .unitDeadline(p.getUnitDeadline())
                .endDate(p.getEndDate())
                .status(p.getStatus())
                .activeStage(stage)
                .createdAt(p.getCreatedAt())
                .build();
    }

    /** So theo mili-giây: Timestamp (từ DB) .equals(Date) luôn sai dù cùng thời điểm. */
    private static long[] milestonesOf(EvaluationPeriod p) {
        return java.util.stream.Stream.of(p.getRatingDeadline(), p.getStartDate(), p.getPersonalDeadline(), DossierWindowPolicy.reviewDeadline(p),
                p.getUnitDeadline(), p.getEndDate()).mapToLong(d -> d == null ? Long.MIN_VALUE : d.getTime()).toArray();
    }

    private static boolean sameTime(Date a, Date b) {
        return a == null ? b == null : b != null && a.getTime() == b.getTime();
    }

    private static String blankToNull(String v) {
        return v == null || v.isBlank() ? null : v.trim();
    }
}
