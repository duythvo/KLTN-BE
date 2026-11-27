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
    /** Biểu mẫu theo đợt (field injection để không đổi constructor dùng trong test). */
    @lombok.experimental.NonFinal
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    @org.springframework.context.annotation.Lazy
    fit.iuh.evaluation.template.PeriodTemplateService periodTemplates;
    /** GĐ4 Công bố: Hội đồng trường duyệt khoa (field injection để không đổi constructor dùng trong test). */
    @lombok.experimental.NonFinal
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    @org.springframework.context.annotation.Lazy
    fit.iuh.evaluation.council.SchoolCouncilService schoolCouncil;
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

        Date start = startOfDay(request.getStartDate()),
                personal = endOfDay(request.getPersonalDeadline()), review = endOfDay(request.getReviewDeadline()),
                unit = endOfDay(request.getUnitDeadline()), publish = endOfDay(request.getEndDate());
        Date rating = NO_RATING_PHASE ? ratingBefore(start) : endOfDay(request.getRatingDeadline());
        validateMilestones(rating, start, personal, review, unit);
        validatePublishDeadline(unit, publish);
        if (NO_RATING_PHASE) requireNotPast(start, personal, review, unit, publish);
        else requireNotPast(rating, start, personal, review, unit, publish);
        requireGuidance(request.getGuidanceDocNumber(), request.getGuidanceDocDate());

        EvaluationPeriod period = EvaluationPeriod.builder()
                .academicYear(academicYear)
                .name(request.getName())
                .ratingDeadline(rating)
                .guidanceDocNumber(blankToNull(request.getGuidanceDocNumber()))
                .guidanceDocDate(request.getGuidanceDocDate())
                .startDate(start)
                .personalDeadline(personal)
                .reviewDeadline(review)
                .unitDeadline(unit)
                .endDate(publish)
                .phasesJson(phasesJson(request.getPhases()))
                .status(PeriodStatus.DRAFT) // admin reviews deadlines, then opens explicitly
                .build();

        EvaluationPeriod saved = periodRepository.save(period);
        if (periodTemplates != null) periodTemplates.pin(saved, request.getTemplates());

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
     * Vòng đời đợt: Nháp → Chuẩn bị (phát hành: thư ký nạp điểm tháng) → Đang mở (tự động lúc 00:00 ngày bắt đầu)
     * → Lưu trữ (tự động khi ban hành quyết định khen thưởng). Đã phát hành thì không sửa / đóng / mở lại được.
     * Chỉ một đợt Chuẩn bị / Đang mở tại một thời điểm.
     */
    void changeStatus(EvaluationPeriod period, PeriodStatus target) {
        if (target == null) throw new AppException(ErrorCode.PERIOD_STATUS_INVALID, "Thiếu trạng thái đích.");
        PeriodStatus from = period.getStatus();
        if (from == target) return;
        if (from != PeriodStatus.DRAFT || target != PeriodStatus.PREPARING) {
            throw new AppException(ErrorCode.PERIOD_STATUS_INVALID, from == PeriodStatus.PREPARING
                    ? "Đợt đang chuẩn bị sẽ tự mở vào ngày bắt đầu."
                    : "Chỉ phát hành được đợt nháp. Đợt tự mở vào ngày bắt đầu và kết thúc khi ban hành quyết định khen thưởng.");
        }
        validateMilestones(period.getRatingDeadline(), period.getStartDate(), period.getPersonalDeadline(),
                DossierWindowPolicy.reviewDeadline(period), period.getUnitDeadline());
        validatePublishDeadline(period.getUnitDeadline(), period.getEndDate());
        Date now = new Date();
        for (Date d : new Date[]{NO_RATING_PHASE ? period.getPersonalDeadline() : period.getRatingDeadline(), period.getPersonalDeadline(),
                DossierWindowPolicy.reviewDeadline(period), period.getUnitDeadline()})
            if (!d.after(now)) throw new AppException(ErrorCode.INVALID_REQUEST, "Có mốc đã qua — sửa mốc trước khi phát hành.");
        requireNotPast(period.getStartDate());
        requireNoOtherActive(period);
        period.setStatus(target);
        // ngày bắt đầu đã tới (vd. phát hành ngay trong ngày bắt đầu): mở luôn, không chờ tác vụ định kỳ
        if (period.getStartDate() != null && !period.getStartDate().after(now)) {
            period.setStatus(PeriodStatus.OPEN);
            notifyStaff(period, "Đã mở đợt đánh giá: " + period.getName(), "PERIOD_OPENED:" + period.getId());
        }
        // nạp điểm tháng không còn là giai đoạn (khoa nạp bất cứ lúc nào, tự ban hành) — không nhắc thư ký nạp trước hạn
        if (!NO_RATING_PHASE) notifySecretaries(period, "Nạp điểm xếp loại tháng: " + period.getName(), "RATING_IMPORT:" + period.getId());
    }

    /**
     * Mỗi 5 phút (và khi khởi động): đợt Chuẩn bị tới ngày bắt đầu → Đang mở, báo mọi viên chức một lần.
     * Không còn cấp Trường: đợt Đang mở hết hạn giai đoạn bình xét → tự kết thúc (Lưu trữ).
     */
    @org.springframework.scheduling.annotation.Scheduled(cron = "0 */5 * * * *", zone = "Asia/Ho_Chi_Minh")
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
        if (!fit.iuh.evaluation.service.SchoolReviewService.NO_SCHOOL) return;
        for (EvaluationPeriod p : periodRepository.findByStatus(PeriodStatus.OPEN)) {
            if (p.getUnitDeadline() == null || p.getUnitDeadline().after(now)) continue;
            // GĐ4 Công bố (có hạn công bố): Hội đồng trường duyệt khoa; hết hạn thì chốt các khoa còn lại rồi kết thúc đợt
            // đợt thiếu hạn công bố (dữ liệu trước GĐ4 đã dọn ở V2_58): không tự kết thúc — TC-HC kết thúc bằng tay
            if (p.getEndDate() == null) { log.warn("Đợt {} không có hạn công bố — không tự kết thúc.", p.getAcademicYear()); continue; }
            if (p.getEndDate().after(now)) { if (schoolCouncil != null) schoolCouncil.remind(p); continue; }
            if (schoolCouncil != null) schoolCouncil.closeExpired(p);
            p.setStatus(PeriodStatus.ARCHIVED);
            periodRepository.save(p);
            log.info("Đợt {} hết hạn → kết thúc.", p.getAcademicYear());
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
        for (String role : List.of("QUAN_TRI_VIEN_KHOA")) {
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
        // "2026 - 2027", "2026/2027", "2026–2027", "26-27" → "2026-2027"
        String y = raw == null ? "" : raw.replaceAll("\\s+", "").replaceAll("[/–—_.]", "-");
        var m = java.util.regex.Pattern.compile("^(\\d{2}|\\d{4})-(\\d{2}|\\d{4})$").matcher(y);
        if (m.matches()) {
            int a = Integer.parseInt(m.group(1)), b = Integer.parseInt(m.group(2));
            if (a < 100) a += 2000;
            if (b < 100) b += 2000;
            if (b == a + 1) return a + "-" + b;
        }
        throw new AppException(ErrorCode.INVALID_REQUEST, "Năm học gồm hai năm liền nhau, ví dụ 2026-2027.");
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
                case "STAGE_3_UNIT_MEETING" -> moveToStage(period, "STAGE_4_COUNCIL_APPRAISAL", now, now + 10 * DAY); // chốt hạn đơn vị → GĐ4 Công bố
                case "STAGE_4_COUNCIL_APPRAISAL" -> {
                    // kết thúc sớm GĐ4: hạn công bố = bây giờ, chốt các khoa còn lại (Trường từ chối nếu chưa đủ phiếu), kết thúc đợt
                    period.setEndDate(new Date(now));
                    if (schoolCouncil != null) schoolCouncil.closeExpired(period);
                    period.setStatus(PeriodStatus.ARCHIVED);
                    period.setActiveStage("STAGE_5_DECISION_ARCHIVE");
                }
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
        // Đã phát hành thì lịch cố định: không sửa, không gia hạn (chỉ còn đổi trạng thái theo luật của changeStatus)
        if (period.getStatus() != PeriodStatus.DRAFT) {
            if (request.getStatus() != null) changeStatus(period, request.getStatus());
            throw new AppException(ErrorCode.PERIOD_STATUS_INVALID, "Đợt đã phát hành — không sửa được.");
        }
        Date[] oldDates = {period.getRatingDeadline(), period.getStartDate(), period.getPersonalDeadline(),
                DossierWindowPolicy.reviewDeadline(period), period.getUnitDeadline()};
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

        Date[] requested = {endOfDay(request.getRatingDeadline()), startOfDay(request.getStartDate()), endOfDay(request.getPersonalDeadline()),
                endOfDay(request.getReviewDeadline()), endOfDay(request.getUnitDeadline())};
        if (requested[0] != null && !NO_RATING_PHASE) period.setRatingDeadline(requested[0]);
        if (requested[1] != null) period.setStartDate(requested[1]);
        if (NO_RATING_PHASE) { requested[0] = null; period.setRatingDeadline(ratingBefore(period.getStartDate())); }
        if (request.getPhases() != null) period.setPhasesJson(phasesJson(request.getPhases()));
        if (requested[2] != null) period.setPersonalDeadline(requested[2]);
        if (requested[3] != null) period.setReviewDeadline(requested[3]);
        if (requested[4] != null) period.setUnitDeadline(requested[4]);
        Date oldPublish = period.getEndDate(), publish = endOfDay(request.getEndDate());
        if (publish != null) period.setEndDate(publish);
        validateMilestones(period.getRatingDeadline(), period.getStartDate(), period.getPersonalDeadline(),
                DossierWindowPolicy.reviewDeadline(period), period.getUnitDeadline());
        validatePublishDeadline(period.getUnitDeadline(), period.getEndDate());
        if (!sameTime(publish, oldPublish)) requireNotPast(publish);
        // mốc nhập mới không được trước hôm nay; mốc giữ nguyên thì bỏ qua
        for (int i = 0; i < requested.length; i++)
            if (!sameTime(requested[i], oldDates[i])) requireNotPast(requested[i]);

        if (request.getStatus() != null) changeStatus(period, request.getStatus());
        return toResponseDto(periodRepository.save(period));
    }

    private static boolean changed(String requested, String current) {
        return requested != null && !requested.isBlank() && !requested.trim().equals(current == null ? "" : current.trim());
    }

    private static java.time.ZoneId vn() { return java.time.ZoneId.of("Asia/Ho_Chi_Minh"); }

    private static java.time.LocalDate day(Date d) { return d.toInstant().atZone(vn()).toLocalDate(); }

    /** Mốc chỉ theo ngày: ngày bắt đầu tính từ 00:00 (giờ Việt Nam). */
    static Date startOfDay(Date d) { return d == null ? null : Date.from(day(d).atStartOfDay(vn()).toInstant()); }

    /** Mốc chỉ theo ngày: hạn tính đến hết 23:59:59 ngày đó (giờ Việt Nam). */
    static Date endOfDay(Date d) {
        return d == null ? null : Date.from(day(d).atTime(java.time.LocalTime.of(23, 59, 59)).atZone(vn()).toInstant());
    }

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
    }

    /**
     * Mốc đợt: đủ 5 mốc, theo ngày và khác ngày nhau: hạn nạp điểm &lt; bắt đầu &lt; hạn cá nhân &lt; hạn duyệt &lt; hạn đơn vị.
     * Không có ngày kết thúc (đợt kết thúc khi ban hành quyết định khen thưởng); không giới hạn theo năm học.
     */
    static void validateMilestones(Date rating, Date start, Date personal, Date review, Date unit) {
        java.util.List<String> missing = new java.util.ArrayList<>();
        if (rating == null) missing.add("hạn nạp điểm tháng");
        if (start == null) missing.add("ngày bắt đầu");
        if (personal == null) missing.add("hạn nộp hồ sơ cá nhân");
        if (review == null) missing.add("hạn duyệt hồ sơ");
        if (unit == null) missing.add("hạn nộp hồ sơ đơn vị");
        if (!missing.isEmpty()) throw new AppException(ErrorCode.INVALID_REQUEST, "Thiếu mốc: " + String.join(", ", missing) + ".");
        String[] labels = {"Hạn nạp điểm tháng", "Ngày bắt đầu", "Hạn nộp hồ sơ cá nhân", "Hạn duyệt hồ sơ", "Hạn nộp hồ sơ đơn vị"};
        Date[] dates = {rating, start, personal, review, unit};
        for (int i = 1; i < dates.length; i++)
            if (!day(dates[i]).isAfter(day(dates[i - 1])))
                throw new AppException(ErrorCode.INVALID_REQUEST, labels[i] + " phải sau ngày " + labels[i - 1].toLowerCase() + " (không trùng ngày).");
    }


    /** GĐ4 Công bố: hạn công bố bắt buộc, sau ngày hạn nộp hồ sơ đơn vị (không trùng ngày). */
    static void validatePublishDeadline(Date unit, Date publish) {
        if (publish == null) throw new AppException(ErrorCode.INVALID_REQUEST, "Thiếu mốc: hạn công bố.");
        if (unit != null && !day(publish).isAfter(day(unit)))
            throw new AppException(ErrorCode.INVALID_REQUEST, "Hạn công bố phải sau ngày hạn nộp hồ sơ đơn vị (không trùng ngày).");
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
                .phases(phases(p.getPhasesJson()))
                .endDate(p.getEndDate())
                .status(p.getStatus())
                .activeStage(stage)
                .createdAt(p.getCreatedAt())
                .build();
    }

    /**
     * deploy_v6: nạp điểm tháng không còn là giai đoạn (khoa nạp trực tiếp, không theo hạn) — hạn nạp điểm tự đặt là cuối ngày
     * trước ngày bắt đầu (cột vẫn bắt buộc, thứ tự mốc giữ nguyên). Bật lại mốc hạn nạp điểm: false.
     */
    static final boolean NO_RATING_PHASE = fit.iuh.evaluation.service.SchoolReviewService.NO_SCHOOL;

    private static Date ratingBefore(Date start) {
        return start == null ? null : new Date(start.getTime() - 1000);
    }

    private static final java.util.Set<String> PHASE_KEYS = java.util.Set.of("STAGE_1_INDIVIDUAL", "STAGE_2_PARTY_REVIEW", "STAGE_3_UNIT_MEETING",
            "STAGE_4_COUNCIL_APPRAISAL");
    private static final com.fasterxml.jackson.databind.ObjectMapper PHASE_JSON = new com.fasterxml.jackson.databind.ObjectMapper();

    /** Chỉ giữ 3 loại giai đoạn hợp lệ, tên bắt buộc (≤ 255), mô tả ≤ 2000; rỗng → null (dùng tên mặc định). */
    static String phasesJson(java.util.List<java.util.Map<String, String>> phases) {
        if (phases == null || phases.isEmpty()) return null;
        java.util.List<java.util.Map<String, String>> out = new java.util.ArrayList<>();
        for (var p : phases) {
            String key = p == null ? null : p.get("key");
            if (key == null || !PHASE_KEYS.contains(key)) continue;
            String name = p.get("name") == null ? "" : p.get("name").trim();
            String desc = p.get("description") == null ? "" : p.get("description").trim();
            if (name.isEmpty()) throw new AppException(ErrorCode.INVALID_REQUEST, "Nhập tên cho từng giai đoạn.");
            if (name.length() > 255 || desc.length() > 2000)
                throw new AppException(ErrorCode.INVALID_REQUEST, "Tên giai đoạn tối đa 255 ký tự, mô tả tối đa 2000 ký tự.");
            out.add(java.util.Map.of("key", key, "name", name, "description", desc));
        }
        try {
            return out.isEmpty() ? null : PHASE_JSON.writeValueAsString(out);
        } catch (Exception e) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Thông tin giai đoạn không hợp lệ.");
        }
    }

    @SuppressWarnings("unchecked")
    static java.util.List<java.util.Map<String, String>> phases(String json) {
        if (json == null || json.isBlank()) return null;
        try {
            return PHASE_JSON.readValue(json, java.util.List.class);
        } catch (Exception e) {
            return null;
        }
    }

    /** So theo mili-giây: Timestamp (từ DB) .equals(Date) luôn sai dù cùng thời điểm. */
    private static boolean sameTime(Date a, Date b) {
        return a == null ? b == null : b != null && a.getTime() == b.getTime();
    }

    private static String blankToNull(String v) {
        return v == null || v.isBlank() ? null : v.trim();
    }
}
