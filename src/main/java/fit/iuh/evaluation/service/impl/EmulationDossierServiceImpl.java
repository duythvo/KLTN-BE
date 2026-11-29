package fit.iuh.evaluation.service.impl;

import fit.iuh.shared.util.JsonUtils;
import fit.iuh.evaluation.dto.EmulationDossierRequestDto;
import fit.iuh.evaluation.dto.EmulationDossierResponseDto;
import fit.iuh.evaluation.dto.EmulationNominationDto;
import fit.iuh.evaluation.engine.EligibilityEngine;
import fit.iuh.evaluation.engine.enums.AnnualEvaluationRating;
import fit.iuh.evaluation.entity.EmulationDossier;
import fit.iuh.evaluation.entity.EmulationNomination;
import fit.iuh.evaluation.entity.EvaluationPeriod;
import fit.iuh.evaluation.entity.PersonalEvaluation;
import fit.iuh.evaluation.entity.enums.EmulationDossierStatus;
import fit.iuh.evaluation.entity.enums.NominationType;
import fit.iuh.evaluation.entity.enums.PeriodStatus;
import fit.iuh.evaluation.entity.enums.PersonalEvaluationStatus;
import fit.iuh.evaluation.event.NotifyEvent;
import fit.iuh.evaluation.repository.EmulationDossierRepository;
import fit.iuh.evaluation.repository.EmulationNominationRepository;
import fit.iuh.evaluation.repository.EvaluationPeriodRepository;
import fit.iuh.evaluation.repository.PersonalEvaluationRepository;
import fit.iuh.evaluation.service.EmulationDossierService;
import fit.iuh.shared.entity.Department;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.repository.department.DepartmentRepository;
import fit.iuh.shared.repository.user.UserRepository;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class EmulationDossierServiceImpl implements EmulationDossierService {

    fit.iuh.evaluation.template.EesMainFormValues formValues;

    fit.iuh.evaluation.policy.EvaluationAccessPolicy access;

    EmulationDossierRepository dossierRepository;
    EmulationNominationRepository nominationRepository;
    EvaluationPeriodRepository periodRepository;
    DepartmentRepository departmentRepository;
    UserRepository userRepository;
    PersonalEvaluationRepository personalEvaluationRepository;
    /** Xét lại LĐTT / CSTĐCS sau họp (PHASE-10 WP2); field injection để không đổi constructor dùng trong test. */
    @lombok.experimental.NonFinal
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    fit.iuh.evaluation.service.MeetingOutcome outcome;
    @lombok.experimental.NonFinal
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    fit.iuh.evaluation.service.UnitEvaluationService unitEvaluationService;
    @lombok.experimental.NonFinal
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    org.springframework.context.ApplicationEventPublisher eventPublisher;
    @lombok.experimental.NonFinal
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    @org.springframework.context.annotation.Lazy
    fit.iuh.evaluation.voting.service.VotingService votingService;
    @lombok.experimental.NonFinal
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    fit.iuh.evaluation.repository.UnitEvaluationRepository unitEvaluationRepository;
    fit.iuh.evaluation.voting.repository.VoteSessionRepository voteSessionRepository;
    fit.iuh.evaluation.voting.repository.VoteCandidateRepository voteCandidateRepository;
    fit.iuh.evaluation.history.AchievementRecordRepository historyRepository;
    /** Mẫu bổ sung của đơn vị (field injection: không đổi constructor dùng trong test). */
    @lombok.experimental.NonFinal
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    @org.springframework.context.annotation.Lazy
    fit.iuh.evaluation.template.SupplementService supplementService;

    @lombok.experimental.NonFinal
    @jakarta.persistence.PersistenceContext
    jakarta.persistence.EntityManager em;
    /** Bộ hồ sơ đã chốt (C2) — field injection: không đổi constructor dùng trong test. */
    @lombok.experimental.NonFinal
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    fit.iuh.evaluation.archive.DossierSnapshotRepository snapshotRepository;

    @Override
    @Transactional
    public EmulationDossierResponseDto getDossier(String periodId, String departmentId, String actorPersonalId) {
        access.requireDepartment(departmentId);
        EvaluationPeriod period = getPeriodById(periodId);
        Department dept = getDepartmentById(departmentId);

        EmulationDossier dossier = dossierRepository
                .findByPeriodIdAndDepartmentId(period.getId(), dept.getId())
                .orElseGet(() -> {
                    EmulationDossier newDossier = EmulationDossier.builder()
                            .period(period)
                            .departmentId(dept.getId())
                            .status(EmulationDossierStatus.DRAFT)
                            .createdBy(actorPersonalId)
                            .build();
                    return dossierRepository.saveAndFlush(newDossier);
                });

        if (editable(dossier)) {
            // Chỉ đọc: dựng lại danh sách để xem nhưng không ghi DB — GET song song (React dev chạy effect 2 lần)
            // từng cùng ghi một dòng → lỗi optimistic lock "Không thể tải hồ sơ". Lưu nháp / nộp mới ghi danh sách.
            dossier.getNominations().size();
            if (em != null) em.detach(dossier);
            rebuildNominations(dossier, period, dept);
        }
        return toResponseDto(dossier, dept, period);
    }

    @Override
    @Transactional
    public EmulationDossierResponseDto saveDraft(EmulationDossierRequestDto request, String actorPersonalId) {
        access.requireDepartment(request.getDepartmentId());
        EvaluationPeriod period = getPeriodById(request.getPeriodId());
        Department dept = getDepartmentById(request.getDepartmentId());

        EmulationDossier dossier = dossierRepository
                .findByPeriodIdAndDepartmentId(period.getId(), dept.getId())
                .orElseGet(() -> EmulationDossier.builder()
                        .period(period)
                        .departmentId(dept.getId())
                        .status(EmulationDossierStatus.DRAFT)
                        .createdBy(actorPersonalId)
                        .build());

        if (!editable(dossier)) throw new AppException(ErrorCode.INVALID_REQUEST, "Hồ sơ đã nộp — chỉ sửa được khi bị trả về.");
        // soạn hồ sơ đơn vị chỉ từ khi vào giai đoạn bình xét
        String notStarted = fit.iuh.evaluation.policy.DossierWindowPolicy.meetingNotStartedReason(period, new Date());
        if (notStarted != null) throw new AppException(ErrorCode.INVALID_REQUEST, notStarted);
        updateFields(dossier, request);
        dossier.setStatus(dossier.getStatus() == EmulationDossierStatus.RETURNED ? EmulationDossierStatus.RETURNED : EmulationDossierStatus.DRAFT);
        dossier.setUpdatedBy(actorPersonalId);

        // Danh sách đề cử do backend lập từ kết quả họp (PHASE-10 WP3) — không nhận từ giao diện
        rebuildNominations(dossier, period, dept);

        EmulationDossier saved = dossierRepository.saveAndFlush(dossier);
        formValues.saveDossier(saved, request.getExtraValues() != null, actorPersonalId);
        return toResponseDto(saved, dept, period);
    }

    @Override
    @Transactional
    public EmulationDossierResponseDto submitDossier(EmulationDossierRequestDto request, String actorPersonalId) {
        access.requireDepartment(request.getDepartmentId());
        EvaluationPeriod period = getPeriodById(request.getPeriodId());
        Department dept = getDepartmentById(request.getDepartmentId());

        // 1. Kiểm tra hạn chót nộp cấp Đơn vị (20/7 16h00)
        if (period.getStatus() != PeriodStatus.OPEN) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Đợt đánh giá hiện không ở trạng thái mở");
        }
        // GĐ3 Công bố: Hội đồng trường từ chối là kết thúc — không nộp lại
        if (dossierRepository.findByPeriodIdAndDepartmentId(period.getId(), dept.getId())
                .map(x -> x.getStatus() == EmulationDossierStatus.RETURNED).orElse(false))
            throw new AppException(ErrorCode.INVALID_REQUEST, "Hồ sơ đã bị Hội đồng trường từ chối — không nộp lại được.");
        if (period.getUnitDeadline() != null && new Date().after(period.getUnitDeadline())) {
            throw new AppException(ErrorCode.PERIOD_DEADLINE_EXCEEDED, "Đã quá hạn nộp hồ sơ thi đua cấp đơn vị (" + fit.iuh.evaluation.policy.DossierWindowPolicy.format(period.getUnitDeadline()) + ").");
        }

        // 2. Lấy bản ghi với khóa bi quan PESSIMISTIC_WRITE chống tranh chấp submit đồng thời
        EmulationDossier dossier = dossierRepository
                .findByPeriodIdAndDepartmentIdWithLock(period.getId(), dept.getId())
                .orElseGet(() -> EmulationDossier.builder()
                        .period(period)
                        .departmentId(dept.getId())
                        .createdBy(actorPersonalId)
                        .build());

        updateFields(dossier, request);
        // Ngày tờ trình = ngày Trưởng đơn vị ký duyệt & nộp (PHASE-16 F) — không nhận từ giao diện; cùng quy ước ngày (UTC 00:00) với ngày gửi lên
        dossier.setProposalDate(Date.from(java.time.LocalDate.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh"))
                .atStartOfDay(java.time.ZoneOffset.UTC).toInstant()));

        if (!editable(dossier)) throw new AppException(ErrorCode.INVALID_REQUEST, "Hồ sơ đã nộp — chỉ nộp lại được khi bị trả về.");

        // 3. Họp đơn vị đã xong: vòng 1 đóng, không còn người chờ xếp loại lại, vòng 2 đóng và không còn bằng phiếu
        requireMeetingFinished(period, dept);

        // 4. Danh sách đề cử lập từ kết quả họp; người đã đạt CSTĐCS ở vòng 2 phải còn đủ điều kiện (điểm tháng 7 thật...)
        rebuildNominations(dossier, period, dept);
        requireNominationsStillEligible(period, dossier);
        requireStepsBeforeMinutes(period, dept, dossier); // đủ nhận xét của lãnh đạo + xong đánh giá đơn vị

        // 5. Danh hiệu tập thể đề nghị phải đạt theo engine (mức xếp loại đơn vị, tỷ lệ LĐTT, CSTĐCS, kỷ luật)
        requireCollectiveTitleEligible(dossier, period, dept);

        // 6. Thành phần hồ sơ CV 882 tr.11 (PHASE-14): hệ thống điền Mẫu 1, 3, 4/5 kèm chữ ký Profile — không cần bản scan.
        //    Bình xét online (2026-11-25): không còn biên bản / thư ký cuộc họp. Bắt buộc: số tờ trình, chữ ký Profile của người nộp, các file đã điền.
        List<String> missingDocs = new ArrayList<>();
        User leader = actor(actorPersonalId);
        // chữ ký chọn khi nộp (Profile hoặc ký mới); không gửi thì dùng chữ ký Profile
        String leaderSig = blank(request.getLeaderSignature()) ? leader.getSignatureUrl() : request.getLeaderSignature();
        if (!blank(request.getLeaderSignature())) fit.iuh.shared.util.SignatureImages.requireValid(leaderSig);
        if (blank(leaderSig)) missingDocs.add("chữ ký Trưởng đơn vị");
        if (blank(dossier.getScannedProposalUrl())) missingDocs.add("file Tờ trình (Mẫu 1)");
        if (blank(dossier.getScannedSummaryListUrl())) missingDocs.add("file Bảng tổng hợp (Mẫu 3)");
        if (collectiveProposed(dossier) && blank(dossier.getScannedCollectiveReportUrl()))
            missingDocs.add("file Báo cáo thành tích tập thể (Mẫu 4 / 5)");
        if (!missingDocs.isEmpty()) throw new AppException(ErrorCode.INVALID_REQUEST, "Hồ sơ còn thiếu: " + String.join(", ", missingDocs) + ".");
        if (supplementService != null)
            supplementService.requireComplete(period.getId(), fit.iuh.evaluation.template.FormSubmission.OwnerType.UNIT, dossier.getId());
        // Mẫu đơn vị sinh theo mẫu của đợt: ô bắt buộc theo mẫu phải có (Mẫu 4 / 5 chỉ khi đề nghị danh hiệu tập thể đó).
        // Tờ trình đọc số tờ trình, Mẫu 4/5 đọc báo cáo tập thể; biến mới đọc "Thông tin bổ sung"; Mẫu 07 kiểm điểm ở bước đánh giá đơn vị.
        if (inputFieldService != null) {
            var extras = extraValues(dossier);
            for (String code : UNIT_FORM_CODES) {
                if (code.equals("MAU_4_TAP_THE_LDTT") && !"TITLE_LDTT_TT".equals(dossier.getUnitTitleProposed())) continue;
                if (code.equals("MAU_5_TAP_THE_LDXS") && !"TITLE_LDXS_TT".equals(dossier.getUnitTitleProposed())) continue;
                if (code.equals("MAU_07_DON_VI")) { inputFieldService.requireValid(code, period.getId(), extras.get(code)); continue; }
                Map<String, Object> mine = extras.getOrDefault(code, Map.of());
                String what = code.equals("MAU_1_TO_TRINH") ? "Tờ trình (Mẫu 1)" : "Báo cáo thành tích tập thể (Mẫu 4/5)";
                inputFieldService.requireValidForm(code, period.getId(), f -> {
                    String v = f.bind() == null ? null : "proposalNumber".equals(f.bind()) ? dossier.getProposalNumber() : meetingField(dossier, f.bind());
                    return f.bind() == null ? mine.get(f.field().name()) : blank(v) ? null : v.trim();
                }, what);
            }
        }
        dossier.setLeaderSignature(leaderSig);
        // Mẫu 6 của người được đề nghị CSTĐCS (bầu, chọn khi bằng tỷ lệ, vượt trần) và Mẫu 6 đã ký lúc họp: dùng chữ ký chọn khi nộp
        Set<String> cstdcsUsers = dossier.getNominations().stream()
                .filter(n -> Boolean.TRUE.equals(n.getIsRecommended()) && n.getUserId() != null && "TITLE_CSTDCS".equals(normalizeTitle(n.getAwardTitle())))
                .map(EmulationNomination::getUserId).collect(java.util.stream.Collectors.toSet());
        List<PersonalEvaluation> mau06Signed = personalEvaluationRepository.findByPeriodIdAndUserIdIn(period.getId(),
                        userRepository.findByDepartment_Id(dept.getId()).stream().map(User::getId).toList()).stream()
                .filter(e -> !blank(e.getLeaderSignatureUrl()) || cstdcsUsers.contains(e.getUserId())).toList();
        mau06Signed.forEach(e -> { e.setLeaderSignatureUrl(leaderSig); e.setLeaderSignerName(leader.getFullName()); });
        personalEvaluationRepository.saveAll(mau06Signed);

        // 7. Trần 15% CSTĐCS (CV 882 tr.5) và cơ chế giải trình (S2-D1: đơn vị dưới 7 LĐTT có chỉ tiêu 0)
        int cstdcsQuota = dossier.getCstdcsQuota() == null ? 0 : dossier.getCstdcsQuota();
        int cstdcsNominated = dossier.getCstdcsNominatedCount() == null ? 0 : dossier.getCstdcsNominatedCount();
        if (Boolean.TRUE.equals(dossier.getIsCeilingExceeded())) {
            boolean hasExplanation = Boolean.TRUE.equals(request.getHasExceptionExplanation()) && !blank(request.getExceptionExplanationText());
            if (!hasExplanation) {
                throw new AppException(ErrorCode.CEILING_15_PERCENT_EXCEEDED, String.format(
                        "Số CSTĐCS đề nghị (%d) vượt chỉ tiêu 15%% (%d = 15%% của %d cá nhân đạt LĐTT). Nhập giải trình để Hội đồng Thi đua - Khen thưởng Trường xem xét.",
                        cstdcsNominated, cstdcsQuota, dossier.getTotalEligibleLdtt()));
            }
            dossier.setStatus(EmulationDossierStatus.PENDING_COUNCIL_EXCEPTION);
        } else {
            dossier.setStatus(EmulationDossierStatus.SUBMITTED);
        }

        dossier.setSubmittedAt(new Date());
        dossier.setSubmittedBy(actorPersonalId);
        dossier.setArchivedFilesJson(null); // nộp (lại): bộ hồ sơ lưu lại theo nội dung mới
        dossier.setUpdatedBy(actorPersonalId);

        EmulationDossier saved = dossierRepository.saveAndFlush(dossier);
        formValues.saveDossier(saved, request.getExtraValues() != null, actorPersonalId);
        markUnitReviewed(period, dept);
        setUnitEvaluationStatus(period.getId(), dept.getId(), fit.iuh.evaluation.entity.enums.UnitEvaluationStatus.SUBMITTED, actorPersonalId);
        // lịch sử thi đua ghi khi Hội đồng trường chốt khoa (GĐ3 Công bố) — xem applySchoolDecision;
        // đợt tạo trước khi có GĐ3 (không có hạn công bố): khoa ký nộp là hoàn tất như cũ
        if (period.getEndDate() == null) recordUnitHistory(saved, period, dept, "Trưởng đơn vị — " + dept.getDepartmentName(),
                " (đơn vị đã duyệt)", fit.iuh.evaluation.history.AchievementRecord.Status.VERIFIED, java.time.LocalDate.now(), saved.getSubmittedBy());
        else if (eventPublisher != null) {
            eventPublisher.publishEvent(fit.iuh.evaluation.event.NotifyEvent.to(fit.iuh.evaluation.event.NotifyEvent.Audience.ROLE,
                    "ADMIN_TCHC", "DOSSIER_PENDING_REVIEW", "Hồ sơ thi đua đơn vị đã nộp: " + dept.getDepartmentName(),
                    dept.getDepartmentName() + " đã nộp hồ sơ đề nghị khen thưởng (" + period.getName() + ")"
                            + (saved.getStatus() == EmulationDossierStatus.PENDING_COUNCIL_EXCEPTION ? " — có giải trình vượt chỉ tiêu CSTĐCS." : "."),
                    "/evaluation/school-council", "DOSSIER_SUBMITTED:" + saved.getId() + ":" + saved.getSubmittedAt().getTime()));
        }


        return toResponseDto(saved, dept, period);
    }

    @Override
    @Transactional
    public EmulationDossierResponseDto approveDossier(String id, String councilNote, String actorPersonalId) {
        EmulationDossier dossier = dossierRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.EMULATION_DOSSIER_NOT_FOUND));

        dossier.setStatus(EmulationDossierStatus.COUNCIL_APPROVED);
        dossier.setCouncilNote(councilNote);
        dossier.setUpdatedBy(actorPersonalId);

        EmulationDossier saved = dossierRepository.save(dossier);
        Department dept = getDepartmentById(saved.getDepartmentId());
        return toResponseDto(saved, dept, saved.getPeriod());
    }

    @Override
    @Transactional
    public EmulationDossierResponseDto returnDossier(String id, String reason, String actorPersonalId) {
        EmulationDossier dossier = dossierRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.EMULATION_DOSSIER_NOT_FOUND));

        dossier.setStatus(EmulationDossierStatus.RETURNED);
        dossier.setCouncilNote("TRẢ VỀ HỒ SƠ: " + reason);
        dossier.setUpdatedBy(actorPersonalId);

        EmulationDossier saved = dossierRepository.save(dossier);
        Department dept = getDepartmentById(saved.getDepartmentId());
        return toResponseDto(saved, dept, saved.getPeriod());
    }

    @Override
    @Transactional(readOnly = true)
    public List<EmulationDossierResponseDto> getDossiersByPeriod(String periodId) {
        EvaluationPeriod period = getPeriodById(periodId);
        List<EmulationDossier> list = dossierRepository.findByPeriodId(period.getId());
        return list.stream().map(d -> {
            Department dept = departmentRepository.findById(d.getDepartmentId()).orElse(null);
            return toResponseDto(d, dept, period);
        }).toList();
    }

    // ── Helper Logic ─────────────────────────────────────────────────────────

    /** Mẫu đơn vị có "Thông tin bổ sung" (biến mới của mẫu mà hệ thống không có dữ liệu). */
    static final List<String> UNIT_FORM_CODES = List.of("MAU_1_TO_TRINH", "MAU_4_TAP_THE_LDTT", "MAU_5_TAP_THE_LDXS", "MAU_07_DON_VI");

    @lombok.experimental.NonFinal
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    @org.springframework.context.annotation.Lazy
    fit.iuh.evaluation.template.EesInputFieldService inputFieldService;

    @SuppressWarnings("unchecked")
    static Map<String, Map<String, Object>> extraValues(EmulationDossier d) {
        if (d.getExtraValuesJson() == null || d.getExtraValuesJson().isBlank()) return Map.of();
        try {
            return JSON.readValue(d.getExtraValuesJson(), Map.class);
        } catch (Exception e) {
            return Map.of();
        }
    }

    private void updateFields(EmulationDossier dossier, EmulationDossierRequestDto req) {
        formValues.loadDossier(dossier);
        if (req.getExtraValues() != null) {
            try {
                dossier.setExtraValuesJson(JSON.writeValueAsString(req.getExtraValues()));
            } catch (Exception e) {
                throw new AppException(ErrorCode.INVALID_REQUEST, "Thông tin bổ sung không hợp lệ.");
            }
        }
        dossier.setProposalNumber(req.getProposalNumber());
        dossier.setProposalDate(req.getProposalDate());
        dossier.setUnitTitleProposed(req.getUnitTitleProposed() != null ? req.getUnitTitleProposed() : "NONE");
        dossier.setMeetingMinutesNumber(req.getMeetingMinutesNumber());
        dossier.setMeetingDate(req.getMeetingDate());
        dossier.setAttendeeCount(req.getAttendeeCount() != null ? req.getAttendeeCount() : 0);
        dossier.setAbsentCount(req.getAbsentCount() != null ? req.getAbsentCount() : 0);
        dossier.setHasExceptionExplanation(Boolean.TRUE.equals(req.getHasExceptionExplanation()));
        dossier.setExceptionExplanationText(req.getExceptionExplanationText());
        // Bản scan có chữ ký: chỉ nhận key do API tải file cấp (không nhận đường dẫn tự do — PHASE-10 WP3)
        dossier.setExceptionAttachmentUrl(scanKey(req.getExceptionAttachmentUrl(), dossier));
        dossier.setScannedCollectiveReportUrl(scanKey(req.getScannedCollectiveReportUrl(), dossier));
        dossier.setScannedProposalUrl(scanKey(req.getScannedProposalUrl(), dossier));
        dossier.setScannedIndividualMinutesUrl(scanKey(req.getScannedIndividualMinutesUrl(), dossier));
        dossier.setScannedQualityMinutesUrl(scanKey(req.getScannedQualityMinutesUrl(), dossier));
        dossier.setScannedMinutesUrl(scanKey(req.getScannedMinutesUrl(), dossier));
        dossier.setScannedSummaryListUrl(scanKey(req.getScannedSummaryListUrl(), dossier));
        dossier.setCollectiveReportJson(req.getCollectiveReportJson());
    }

    // ── PHASE-14: chữ ký biên bản & trưởng đơn vị ────────────────────────────

    private static final com.fasterxml.jackson.databind.ObjectMapper JSON = new com.fasterxml.jackson.databind.ObjectMapper();
    private static final Set<String> LEADER_ROLES = Set.of("QUAN_TRI_VIEN_KHOA");

    /** Trường thông tin cuộc họp nhập ở giao diện (lưu trong collectiveReportJson). */
    private static String meetingField(EmulationDossier d, String key) {
        try {
            if (blank(d.getCollectiveReportJson())) return "";
            return JSON.readTree(d.getCollectiveReportJson()).path(key).asText("").trim();
        } catch (Exception e) {
            return "";
        }
    }

    private static String day(Date date) {
        return date == null ? "" : new java.text.SimpleDateFormat("yyyy-MM-dd").format(date);
    }

    private static long recommended(EmulationDossier d, String title) {
        return d.getNominations().stream().filter(n -> Boolean.TRUE.equals(n.getIsRecommended()) && title.equals(normalizeTitle(n.getAwardTitle()))).count();
    }

    private static boolean hasRole(User u, Set<String> roles) {
        return u.getRoles() != null && u.getRoles().stream().anyMatch(r -> roles.contains(r.getName()));
    }

    /** Trưởng đơn vị: người được đặt làm trưởng đơn vị; chưa đặt thì người giữ vai trò QUAN_TRI_VIEN_KHOA (mỗi khoa 1 người). */
    private Optional<User> leaderOf(String departmentId) {
        Department dept = departmentRepository.findById(departmentId).orElse(null);
        if (dept != null && dept.getHeadUserId() != null) {
            Optional<User> head = userRepository.findById(dept.getHeadUserId());
            if (head.isPresent()) return head;
        }
        List<User> staff = userRepository.findByDepartment_Id(departmentId);
        return staff.stream().filter(u -> hasRole(u, LEADER_ROLES)).findFirst();
    }

    private User actor(String personalId) {
        return userRepository.findByPersonalId(personalId).orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));
    }

    private static final Map<AnnualEvaluationRating, String> RATING_LABEL = Map.of(
            AnnualEvaluationRating.HOAN_THANH_XUAT_SAC_NHIEM_VU, "Hoàn thành xuất sắc nhiệm vụ",
            AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU, "Hoàn thành tốt nhiệm vụ",
            AnnualEvaluationRating.HOAN_THANH_NHIEM_VU, "Hoàn thành nhiệm vụ",
            AnnualEvaluationRating.KHONG_HOAN_THANH_NHIEM_VU, "Không hoàn thành nhiệm vụ");

    /** Hồ sơ được nhận xét: đã duyệt vào bình xét, trừ trưởng đơn vị (lãnh đạo trực tiếp của trưởng đơn vị là Ban giám hiệu). */
    private List<PersonalEvaluation> commentable(EvaluationPeriod period, Department dept) {
        String leaderId = leaderOf(dept.getId()).map(User::getId).orElse(null);
        List<String> ids = userRepository.findByDepartment_Id(dept.getId()).stream().filter(User::isEvaluatedStaff).map(User::getId).toList();
        if (ids.isEmpty()) return List.of();
        return personalEvaluationRepository.findByPeriodIdAndUserIdIn(period.getId(), ids).stream()
                .filter(e -> e.getStatus() != null && e.getStatus().isApprovedForEmulation())
                .filter(e -> !Objects.equals(e.getUserId(), leaderId)).toList();
    }

    private boolean meetingDone(EvaluationPeriod period, Department dept) {
        return votingService == null || votingService.meetingFinished(period.getId(), dept.getId());
    }

    /** Thứ tự sau họp: nhận xét của lãnh đạo đủ cho mọi người → đánh giá đơn vị (Mẫu 07, + Mẫu 4/5) → tờ trình / biên bản. */
    private void requireStepsBeforeMinutes(EvaluationPeriod period, Department dept, EmulationDossier d) {
        if (!meetingDone(period, dept)) throw new AppException(ErrorCode.INVALID_REQUEST, "Cuộc họp chưa xong (chưa đóng vòng bầu CSTĐCS).");
        boolean commentRequired = inputFieldService == null || inputFieldService.leaderFields("MAU_01", period.getId()).isEmpty()
                || inputFieldService.leaderFields("MAU_01", period.getId()).stream().anyMatch(f -> "leaderComment".equals(f.bind()) && Boolean.TRUE.equals(f.field().required()));
        List<String> noComment = !commentRequired ? List.of() : commentable(period, dept).stream().filter(e -> blank(e.getLeaderComment()))
                .map(e -> userRepository.findById(e.getUserId()).map(User::getFullName).orElse(e.getUserId())).toList();
        if (!noComment.isEmpty())
            throw new AppException(ErrorCode.INVALID_REQUEST, "Chưa có nhận xét của lãnh đạo: " + String.join(", ", noComment) + ".");
        var unit = unitEvaluationRepository == null ? null : unitEvaluationRepository.findByPeriodIdAndDepartmentId(period.getId(), dept.getId()).orElse(null);
        if (unit == null || unit.getProposedRating() == null)
            throw new AppException(ErrorCode.INVALID_REQUEST, "Chưa xong đánh giá đơn vị: chọn mức xếp loại đơn vị và lưu Mẫu 07.");
        UnitEvaluationServiceImpl.validatedCriteria(formValues.unitCriteria(unit), new UnitEvaluationServiceImpl.CriteriaII1(null, null, null),
                inputFieldService == null ? null : inputFieldService.requiredBinds("MAU_07_DON_VI", period.getId()));
        String cap = unitEvaluationService == null ? null : unitEvaluationService.ratingCapViolation(period.getId(), dept.getId(), unit.getProposedRating());
        if (cap != null) throw new AppException(ErrorCode.RATING_CAP_VIOLATED, cap);
    }

    /** Ý kiến tập thể (Mẫu 01/02 III.1) từ biểu quyết vòng 1. */
    private String collectiveOpinion(PersonalEvaluation e, Optional<Round> r1) {
        var c = r1.map(r -> r.byEvaluation().get(e.getId())).orElse(null);
        if (c == null) return "";
        int basis = r1.get().basis();
        int agree = c.getAgreeVotes() == null ? 0 : c.getAgreeVotes();
        String pct = basis > 0 ? new java.text.DecimalFormat("0.##").format(agree * 100.0 / basis).replace('.', ',') : "0";
        String day = r1.get().session().getOpenedAt() == null ? "" : " ngày " + new java.text.SimpleDateFormat("dd/MM/yyyy").format(r1.get().session().getOpenedAt());
        String head = "Tập thể đơn vị họp" + day + ", biểu quyết " + agree + "/" + basis + " (" + pct + "%) đồng ý ";
        if (Boolean.TRUE.equals(c.getIsPassed()))
            return head + "xếp loại: " + RATING_LABEL.getOrDefault(MeetingRating.of(e), "") + ".";
        return head + "mức tự xếp loại; đơn vị xếp loại lại: " + RATING_LABEL.getOrDefault(e.getUnitRating(), "")
                + (blank(e.getUnitRatingNote()) ? "" : " (" + e.getUnitRatingNote().trim() + ")") + ".";
    }

    /** Mức xếp loại dùng: mức đơn vị chốt, chưa có thì mức tự xếp loại. */
    private static final class MeetingRating {
        static AnnualEvaluationRating of(PersonalEvaluation e) { return e.getUnitRating() != null ? e.getUnitRating() : e.getSelfRating(); }
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> getLeaderComments(String periodId, String departmentId, String actorPersonalId) {
        access.requireDepartment(departmentId);
        EvaluationPeriod period = getPeriodById(periodId);
        Department dept = getDepartmentById(departmentId);
        var r1 = finishedRound(period, dept, fit.iuh.evaluation.voting.entity.enums.VoteSessionKind.UNIT_RATING);
        var d = dossierRepository.findByPeriodIdAndDepartmentId(periodId, departmentId).orElse(null);
        Set<String> cstdcs = new HashSet<>();
        if (d != null) d.getNominations().stream().filter(n -> Boolean.TRUE.equals(n.getIsRecommended()) && "TITLE_CSTDCS".equals(normalizeTitle(n.getAwardTitle())))
                .forEach(n -> cstdcs.add(n.getUserId()));
        List<Map<String, Object>> rows = new ArrayList<>();
        List<PersonalEvaluation> evals = new ArrayList<>(commentable(period, dept));
        String leaderId = leaderOf(departmentId).map(User::getId).orElse(null);
        if (leaderId != null) personalEvaluationRepository.findByPeriodIdAndUserId(periodId, leaderId)
                .filter(e -> e.getStatus() != null && e.getStatus().isApprovedForEmulation()).ifPresent(evals::add);
        Map<String, User> usersById = new HashMap<>();
        userRepository.findAllById(evals.stream().map(PersonalEvaluation::getUserId).filter(Objects::nonNull).distinct().toList())
                .forEach(u -> usersById.put(u.getId(), u));
        for (PersonalEvaluation e : evals) {
            User u = usersById.get(e.getUserId());
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("evaluationId", e.getId());
            row.put("userId", e.getUserId());
            row.put("fullName", u == null ? e.getUserId() : u.getFullName());
            row.put("personalId", u == null ? "" : u.getPersonalId());
            row.put("rating", MeetingRating.of(e));
            row.put("rerated", e.getUnitRating() != null && e.getUnitRating() != e.getSelfRating());
            row.put("cstdcs", cstdcs.contains(e.getUserId()));
            row.put("collectiveOpinion", collectiveOpinion(e, r1));
            row.put("leaderComment", e.getLeaderComment());
            // hồ sơ của chính trưởng đơn vị: bỏ trống nhận xét + chữ ký lãnh đạo trực tiếp (Mẫu 01 III.2)
            row.put("leaderSelf", Objects.equals(e.getUserId(), leaderId));
            rows.add(row);
        }
        rows.sort(java.util.Comparator.comparing(r -> String.valueOf(r.get("fullName"))));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("meetingFinished", meetingDone(period, dept));
        out.put("editable", d == null || editable(d));
        out.put("leaderName", leaderOf(departmentId).map(User::getFullName).orElse(""));
        out.put("rows", rows);
        return out;
    }

    @Override
    @Transactional
    public Map<String, Object> applyLeaderComment(String periodId, String departmentId, List<String> evaluationIds, String comment,
                                                  Map<String, Object> extraValues, String actorPersonalId) {
        access.requireDepartment(departmentId);
        EvaluationPeriod period = getPeriodById(periodId);
        Department dept = getDepartmentById(departmentId);
        User actor = actor(actorPersonalId);
        if (!hasRole(actor, LEADER_ROLES)) throw new AppException(ErrorCode.UNAUTHORIZED, "Chỉ Trưởng khoa nhận xét.");
        if (!meetingDone(period, dept)) throw new AppException(ErrorCode.INVALID_REQUEST, "Chỉ nhận xét sau khi họp xong (đã đóng vòng bầu CSTĐCS).");
        var d = dossierRepository.findByPeriodIdAndDepartmentId(periodId, departmentId).orElse(null);
        if (d != null && !editable(d)) throw new AppException(ErrorCode.INVALID_REQUEST, "Hồ sơ đơn vị đã nộp — không sửa nhận xét.");
        String text = comment == null ? "" : comment.trim();
        Map<String, Object> extras = extraValues == null ? Map.of() : extraValues;
        // phần nhận xét sinh theo mẫu Mẫu 01 của đợt: kiểm đúng ô + bắt buộc của mẫu; chưa có mẫu V3 → bắt nội dung như trước
        var leaderForm = inputFieldService == null ? List.<fit.iuh.evaluation.template.EesInputFieldService.FormField>of()
                : inputFieldService.leaderFields("MAU_01", periodId);
        if (leaderForm.isEmpty()) {
            if (text.isEmpty()) throw new AppException(ErrorCode.INVALID_REQUEST, "Nhập nội dung nhận xét.");
        } else {
            inputFieldService.requireValidForm("MAU_01", periodId, leaderForm, f -> "leaderComment".equals(f.bind())
                    ? (text.isEmpty() ? null : text) : extras.get(f.field().name()), "Nhận xét của lãnh đạo");
        }
        if (text.length() > 2000) throw new AppException(ErrorCode.INVALID_REQUEST, "Nhận xét tối đa 2000 ký tự.");
        if (evaluationIds == null || evaluationIds.isEmpty()) throw new AppException(ErrorCode.INVALID_REQUEST, "Chọn ít nhất một người.");
        Map<String, PersonalEvaluation> allowed = new HashMap<>();
        commentable(period, dept).forEach(e -> allowed.put(e.getId(), e));
        List<PersonalEvaluation> targets = new ArrayList<>();
        for (String id : new LinkedHashSet<>(evaluationIds)) {
            PersonalEvaluation e = allowed.get(id);
            if (e == null) throw new AppException(ErrorCode.INVALID_REQUEST, "Có hồ sơ không thuộc danh sách được nhận xét của đơn vị.");
            e.setLeaderComment(text);
            if (!extras.isEmpty()) {
                formValues.loadPersonal(e);
                e.setExtraValuesJson(mergeJson(e.getExtraValuesJson(), extras));
                formValues.savePersonalExtras(e, actorPersonalId);
            }
            targets.add(e);
        }
        personalEvaluationRepository.saveAll(targets);
        return getLeaderComments(periodId, departmentId, actorPersonalId);
    }

    /** Gộp biến mới của lãnh đạo vào "Thông tin bổ sung" của hồ sơ (cùng chỗ với biến mới của người kê khai, khác tên). */
    private static String mergeJson(String json, Map<String, Object> extras) {
        try {
            Map<String, Object> m = blank(json) ? new LinkedHashMap<>() : JSON.readValue(json, LinkedHashMap.class);
            m.putAll(extras);
            return JSON.writeValueAsString(m);
        } catch (Exception e) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Thông tin bổ sung không hợp lệ.");
        }
    }

    private void notify(NotifyEvent e) {
        if (eventPublisher != null) eventPublisher.publishEvent(e);
    }

    static final String SCHOOL_AUTHORITY = "Trường ĐHCN TPHCM";

    /**
     * GĐ3 Công bố: Hội đồng trường chốt một khoa. Duyệt → hồ sơ "Trường đã duyệt", viên chức FINAL_APPROVED, lịch sử đã xác thực;
     * từ chối → hồ sơ trả về (không nộp lại), lịch sử ghi "Trường từ chối" (REJECTED, không tính danh hiệu).
     * Lịch sử theo kết quả của khoa: xếp loại cá nhân, LĐTT / CSTĐCS đề nghị, xếp loại và danh hiệu tập thể; số văn bản = số tờ trình.
     */
    @Override
    @Transactional
    public void applySchoolDecision(String dossierId, boolean approved, java.time.LocalDate day, String by) {
        EmulationDossier d = dossierRepository.findById(dossierId).orElseThrow(() -> new AppException(ErrorCode.EMULATION_DOSSIER_NOT_FOUND));
        if (d.getStatus() != EmulationDossierStatus.SUBMITTED && d.getStatus() != EmulationDossierStatus.PENDING_COUNCIL_EXCEPTION) return;
        EvaluationPeriod period = d.getPeriod();
        Department dept = getDepartmentById(d.getDepartmentId());
        recordUnitHistory(d, period, dept, SCHOOL_AUTHORITY, approved ? " (Trường đã duyệt)" : " (Trường từ chối)",
                approved ? fit.iuh.evaluation.history.AchievementRecord.Status.VERIFIED : fit.iuh.evaluation.history.AchievementRecord.Status.REJECTED,
                day, by);
        d.setStatus(approved ? EmulationDossierStatus.COUNCIL_APPROVED : EmulationDossierStatus.RETURNED);
        d.setCouncilNote(approved ? "Hội đồng trường đã duyệt" : "Hội đồng trường từ chối");
        d.setUpdatedBy(by);
        dossierRepository.save(d);
        setUnitEvaluationStatus(period.getId(), dept.getId(), approved ? fit.iuh.evaluation.entity.enums.UnitEvaluationStatus.APPROVED
                : fit.iuh.evaluation.entity.enums.UnitEvaluationStatus.RETURNED, by);
        if (approved) {
            List<String> userIds = userRepository.findByDepartment_Id(dept.getId()).stream().map(User::getId).toList();
            List<PersonalEvaluation> evals = personalEvaluationRepository.findByPeriodIdAndUserIdIn(period.getId(), userIds).stream()
                    .filter(e -> e.getStatus() == PersonalEvaluationStatus.UNIT_REVIEWED).toList();
            evals.forEach(e -> e.setStatus(PersonalEvaluationStatus.FINAL_APPROVED));
            personalEvaluationRepository.saveAll(evals);
        }
        notify(NotifyEvent.to(NotifyEvent.Audience.UNIT_APPROVERS, dept.getDepartmentCode(),
                approved ? "DOSSIER_APPROVED" : "DOSSIER_RETURNED",
                approved ? "Hội đồng trường đã duyệt hồ sơ thi đua của khoa" : "Hội đồng trường từ chối hồ sơ thi đua của khoa",
                period.getName() + (approved ? " — kết quả đã ghi vào Lịch sử thi đua." : " — hồ sơ không được thông qua."),
                "/unit/emulation-proposal?tab=submit", "SCHOOL_DECISION:" + d.getId()));
    }

    /** Mẫu 07 nằm trong bộ hồ sơ khoa: trạng thái đi cùng hồ sơ thi đua (nộp → Đã nộp; Trường duyệt / từ chối). */
    private void setUnitEvaluationStatus(String periodId, String departmentId, fit.iuh.evaluation.entity.enums.UnitEvaluationStatus status, String by) {
        if (unitEvaluationRepository == null) return;
        unitEvaluationRepository.findByPeriodIdAndDepartmentId(periodId, departmentId).ifPresent(u -> {
            u.setStatus(status);
            if (status == fit.iuh.evaluation.entity.enums.UnitEvaluationStatus.SUBMITTED) {
                u.setSubmittedAt(new Date());
                u.setSubmittedBy(by);
            }
            u.setUpdatedBy(by);
            unitEvaluationRepository.save(u);
        });
    }

    private void recordUnitHistory(EmulationDossier d, EvaluationPeriod period, Department dept, String authority, String suffix,
                                   fit.iuh.evaluation.history.AchievementRecord.Status status, java.time.LocalDate day, String by) {
        if (historyRepository == null) return;
        String number = blank(d.getProposalNumber()) ? "—" : d.getProposalNumber().trim();
        java.util.function.BiFunction<fit.iuh.evaluation.history.AchievementCode, String, fit.iuh.evaluation.history.AchievementRecord> rec = (code, userId) ->
                fit.iuh.evaluation.history.AchievementRecord.builder()
                        .subjectType(userId != null ? fit.iuh.evaluation.history.AchievementRecord.SubjectType.PERSON
                                : fit.iuh.evaluation.history.AchievementRecord.SubjectType.UNIT)
                        .userId(userId).departmentId(userId == null ? dept.getId() : null).kind(code.getKind())
                        .academicYear(period.getAcademicYear()).code(code).content(code.getLabel() + suffix)
                        .decisionNumber(number).decisionDate(day).issuingAuthority(authority)
                        .source(fit.iuh.evaluation.history.AchievementRecord.Source.SYSTEM)
                        .status(status)
                        .reviewedBy(by).reviewedAt(java.time.Instant.now()).createdBy(by).build();
        List<fit.iuh.evaluation.history.AchievementRecord> history = new ArrayList<>();
        List<String> userIds = userRepository.findByDepartment_Id(dept.getId()).stream().map(User::getId).toList();
        for (PersonalEvaluation e : personalEvaluationRepository.findByPeriodIdAndUserIdIn(period.getId(), userIds)) {
            if (e.getStatus() != PersonalEvaluationStatus.UNIT_REVIEWED) continue;
            var rating = e.getUnitRating() != null ? e.getUnitRating() : e.getSelfRating();
            if (rating != null) history.add(rec.apply(fit.iuh.evaluation.history.AchievementCode.valueOf(rating.name()), e.getUserId()));
            // một năm một danh hiệu: CSTĐCS (đã gồm LĐTT — AchievementCode.countsAsLdtt) hoặc LĐTT
            if (nominated(d, e.getUserId(), "CSTDCS")) history.add(rec.apply(fit.iuh.evaluation.history.AchievementCode.CHIEN_SI_THI_DUA_CO_SO, e.getUserId()));
            else if (nominated(d, e.getUserId(), "LDTT")) history.add(rec.apply(fit.iuh.evaluation.history.AchievementCode.LAO_DONG_TIEN_TIEN, e.getUserId()));
        }
        unitEvaluationRepository.findByPeriodIdAndDepartmentId(period.getId(), dept.getId())
                .map(u -> u.getProposedRating()).ifPresent(r -> history.add(rec.apply(fit.iuh.evaluation.history.AchievementCode.valueOf(r.name()), null)));
        if ("TITLE_LDTT_TT".equals(d.getUnitTitleProposed()))
            history.add(rec.apply(fit.iuh.evaluation.history.AchievementCode.TAP_THE_LAO_DONG_TIEN_TIEN, null));
        if ("TITLE_LDXS_TT".equals(d.getUnitTitleProposed()))
            history.add(rec.apply(fit.iuh.evaluation.history.AchievementCode.TAP_THE_LAO_DONG_XUAT_SAC, null));
        historyRepository.saveAll(history);
    }

    private static boolean nominated(EmulationDossier d, String userId, String code) {
        return d.getNominations() != null && d.getNominations().stream().anyMatch(n -> Boolean.TRUE.equals(n.getIsRecommended())
                && userId.equals(n.getUserId()) && n.getAwardTitle() != null && n.getAwardTitle().contains(code));
    }

    /** The unit meeting has reviewed its staff once the unit submits its emulation dossier. */
    private void markUnitReviewed(EvaluationPeriod period, Department dept) {
        List<String> userIds = userRepository.findByDepartment_Id(dept.getId()).stream().map(User::getId).toList();
        if (userIds.isEmpty()) return;
        List<PersonalEvaluation> evals = personalEvaluationRepository.findByPeriodIdAndUserIdIn(period.getId(), userIds).stream()
                .filter(e -> e.getStatus() == PersonalEvaluationStatus.UNIT_APPROVED)
                .toList();
        evals.forEach(e -> e.setStatus(PersonalEvaluationStatus.UNIT_REVIEWED));
        personalEvaluationRepository.saveAll(evals);
    }

    /** "TITLE_CSTĐCS" và "TITLE_CSTDCS" là cùng một danh hiệu. */
    static String normalizeTitle(String title) {
        return title == null ? "" : title.trim().toUpperCase().replace('Đ', 'D');
    }

    private static boolean blank(String v) {
        return v == null || v.isBlank();
    }

    private static boolean editable(EmulationDossier d) {
        return d.getStatus() == null || d.getStatus() == EmulationDossierStatus.DRAFT || d.getStatus() == EmulationDossierStatus.RETURNED;
    }

    private static boolean collectiveProposed(EmulationDossier d) {
        return "TITLE_LDTT_TT".equals(d.getUnitTitleProposed()) || "TITLE_LDXS_TT".equals(d.getUnitTitleProposed());
    }

    private static String scanKey(String key, EmulationDossier d) {
        if (blank(key)) return null;
        String k = key.trim();
        if (!fit.iuh.evaluation.storage.EvaluationFileStorage.isDossierScanKey(k, d.getDepartmentId()))
            throw new AppException(ErrorCode.INVALID_REQUEST, "Bản scan phải được tải lên qua hệ thống (PDF, JPG hoặc PNG).");
        return k;
    }

    /** Một vòng họp đơn vị đã kết thúc: phiên, ứng viên theo hồ sơ và mẫu số tỷ lệ (số người dự họp). */
    private record Round(fit.iuh.evaluation.voting.entity.VoteSession session,
                         Map<String, fit.iuh.evaluation.voting.entity.VoteCandidate> byEvaluation, int basis) {}

    private java.util.Optional<Round> finishedRound(EvaluationPeriod period, Department dept, fit.iuh.evaluation.voting.entity.enums.VoteSessionKind kind) {
        return voteSessionRepository.findFirstByPeriodIdAndDepartmentIdAndKindOrderByCreatedAtDesc(period.getId(), dept.getId(), kind)
                .filter(s -> s.getStatus() == fit.iuh.evaluation.voting.entity.enums.VoteSessionStatus.CLOSED
                        || s.getStatus() == fit.iuh.evaluation.voting.entity.enums.VoteSessionStatus.PUBLISHED)
                .map(s -> {
                    Map<String, fit.iuh.evaluation.voting.entity.VoteCandidate> byEval = new HashMap<>();
                    for (var c : voteCandidateRepository.findBySessionIdOrderByOrderIndexAsc(s.getId()))
                        if (c.getEvaluationId() != null) byEval.put(c.getEvaluationId(), c);
                    int basis = s.getAttendeeCount() != null ? s.getAttendeeCount()
                            : s.getTotalParticipatedVoters() == null ? 0 : s.getTotalParticipatedVoters();
                    return new Round(s, byEval, basis);
                });
    }

    private void requireMeetingFinished(EvaluationPeriod period, Department dept) {
        Round r1 = finishedRound(period, dept, fit.iuh.evaluation.voting.entity.enums.VoteSessionKind.UNIT_RATING)
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Chưa kết thúc vòng biểu quyết xếp loại của cuộc họp đơn vị."));
        List<String> rerate = new ArrayList<>();
        var failed = r1.byEvaluation().values().stream().filter(c -> !Boolean.TRUE.equals(c.getIsPassed())).toList();
        Set<String> notRerated = new HashSet<>();
        personalEvaluationRepository.findAllById(failed.stream().map(c -> c.getEvaluationId()).filter(Objects::nonNull).toList())
                .forEach(e -> { if (e.getUnitRating() == null) notRerated.add(e.getId()); });
        for (var c : failed) if (notRerated.contains(c.getEvaluationId())) rerate.add(c.getNomineeName());
        if (!rerate.isEmpty()) throw new AppException(ErrorCode.INVALID_REQUEST, "Còn người chờ đơn vị xếp loại lại: " + String.join(", ", rerate));
        var r2 = voteSessionRepository.findFirstByPeriodIdAndDepartmentIdAndKindOrderByCreatedAtDesc(
                period.getId(), dept.getId(), fit.iuh.evaluation.voting.entity.enums.VoteSessionKind.UNIT_CSTDCS);
        if (r2.isPresent()) {
            if (r2.get().getStatus() == fit.iuh.evaluation.voting.entity.enums.VoteSessionStatus.OPENED)
                throw new AppException(ErrorCode.INVALID_REQUEST, "Vòng bầu CSTĐCS chưa kết thúc.");
            boolean tie = voteCandidateRepository.findBySessionIdOrderByOrderIndexAsc(r2.get().getId()).stream().anyMatch(c -> c.getIsPassed() == null);
            if (tie) throw new AppException(ErrorCode.INVALID_REQUEST, "Vòng bầu CSTĐCS còn người bằng phiếu ở ngưỡng chỉ tiêu — chủ trì chọn trước khi nộp.");
        }
        if (votingService != null && !votingService.meetingFinished(period.getId(), dept.getId()))
            throw new AppException(ErrorCode.INVALID_REQUEST, "Cuộc họp chưa xong: còn người đủ điều kiện CSTĐCS nhưng chưa bầu vòng 2.");
    }

    /**
     * Danh sách đề cử do backend lập từ kết quả họp (PHASE-10 WP3), không nhận từ giao diện:
     * LĐTT — người còn đạt sau họp (MeetingOutcome), số phiếu lấy từ vòng 1; CSTĐCS — người ở vòng 2 (đạt = được bầu);
     * tập thể — danh hiệu đơn vị đề nghị. Tỷ lệ tính trên số người dự họp (S2-D2).
     */
    private void rebuildNominations(EmulationDossier dossier, EvaluationPeriod period, Department dept) {
        int totalLdtt = calculateEligibleLdtt(period, dept);
        int quota = EligibilityEngine.calculateUnitCstdcsCeiling(totalLdtt, null); // 15% số LĐTT (CV 882 tr.5)
        dossier.setTotalEligibleLdtt(totalLdtt);
        dossier.setCstdcsQuota(quota);

        List<User> staff = userRepository.findByDepartment_Id(dept.getId()).stream().filter(User::isEvaluatedStaff).toList();
        List<PersonalEvaluation> evals = staff.isEmpty() ? List.of()
                : personalEvaluationRepository.findByPeriodIdAndUserIdIn(period.getId(), staff.stream().map(User::getId).toList());
        var r1 = finishedRound(period, dept, fit.iuh.evaluation.voting.entity.enums.VoteSessionKind.UNIT_RATING);
        var r2 = finishedRound(period, dept, fit.iuh.evaluation.voting.entity.enums.VoteSessionKind.UNIT_CSTDCS);

        List<EmulationNomination> list = new ArrayList<>();
        if (outcome != null) outcome.warm(evals);
        for (PersonalEvaluation e : evals) {
            if (e.getStatus() == null || !e.getStatus().isApprovedForEmulation()) continue;
            boolean ldtt = outcome != null ? outcome.ldtt(e).eligible()
                    : e.getRegisteredTitlesJson() != null && e.getRegisteredTitlesJson().contains("TITLE_LDTT_CN");
            if (ldtt) {
                var c = r1.map(r -> r.byEvaluation().get(e.getId())).orElse(null);
                String note = c != null && !Boolean.TRUE.equals(c.getIsPassed()) && e.getUnitRating() != null
                        ? "Đơn vị xếp loại lại" + (e.getUnitRatingNote() == null ? "" : ": " + e.getUnitRatingNote()) : null;
                list.add(nomination(dossier, e.getUserId(), "TITLE_LDTT_CN", true, c, r1.map(Round::basis).orElse(0), note));
            }
            var c2 = r2.map(r -> r.byEvaluation().get(e.getId())).orElse(null);
            if (c2 != null) {
                list.add(nomination(dossier, e.getUserId(), "TITLE_CSTDCS", Boolean.TRUE.equals(c2.getIsPassed()), c2, r2.get().basis(),
                        Boolean.TRUE.equals(c2.getOverCeiling()) ? "Vượt trần 15% — " + c2.getOverCeilingReason() : null));
            }
        }
        if (collectiveProposed(dossier)) {
            list.add(EmulationNomination.builder().dossier(dossier).nominationType(NominationType.COLLECTIVE)
                    .awardTitle(dossier.getUnitTitleProposed()).isRecommended(true).voteCount(0).voteTotal(0).votePercentage(0.0).build());
        }
        dossier.getNominations().clear();
        dossier.getNominations().addAll(list);

        long cstdcs = list.stream().filter(n -> "TITLE_CSTDCS".equals(n.getAwardTitle()) && Boolean.TRUE.equals(n.getIsRecommended())).count();
        dossier.setCstdcsNominatedCount((int) cstdcs);
        // Vượt trần cần giải trình: chỉ tiêu = 0 (S2-D1) hoặc Trưởng khoa đề nghị vượt trần (2026-11-29). Chỉ tiêu giảm sau khi đã
        // bầu (vd nạp lại điểm làm giảm LĐTT): giữ kết quả bầu, không bắt giải trình (PHASE-12 H10).
        boolean overCeiling = r2.map(r -> r.byEvaluation().values().stream().anyMatch(c -> Boolean.TRUE.equals(c.getOverCeiling()))).orElse(false);
        dossier.setIsCeilingExceeded(cstdcs > quota && quota == 0 || overCeiling);
    }

    private static EmulationNomination nomination(EmulationDossier d, String userId, String title, boolean recommended,
                                                  fit.iuh.evaluation.voting.entity.VoteCandidate c, int basis, String note) {
        int agree = c == null || c.getAgreeVotes() == null ? 0 : c.getAgreeVotes();
        return EmulationNomination.builder().dossier(d).userId(userId).nominationType(NominationType.INDIVIDUAL).awardTitle(title)
                .isRecommended(recommended).voteCount(agree).voteTotal(basis)
                .votePercentage(basis == 0 ? 0.0 : Math.round(agree * 10000.0 / basis) / 100.0).note(note).build();
    }

    private void requireCollectiveTitleEligible(EmulationDossier dossier, EvaluationPeriod period, Department dept) {
        if (!collectiveProposed(dossier) || unitEvaluationService == null) return;
        var pre = unitEvaluationService.getUnitPrecheckSummary(period.getId(), dept.getId());
        var result = "TITLE_LDXS_TT".equals(dossier.getUnitTitleProposed()) ? pre.getUnitLdxsResult() : pre.getUnitLdttResult();
        if (result == null || !result.eligible()) {
            String name = "TITLE_LDXS_TT".equals(dossier.getUnitTitleProposed()) ? "Tập thể Lao động xuất sắc" : "Tập thể Lao động tiên tiến";
            List<String> reasons = result == null ? List.of() : !result.failedReasons().isEmpty() ? result.failedReasons() : result.pendingReasons();
            throw new AppException(ErrorCode.INVALID_REQUEST, "Đơn vị chưa đạt " + name + ": " + String.join("; ", reasons));
        }
    }

    private void requireNominationsStillEligible(EvaluationPeriod period, EmulationDossier dossier) {
        if (outcome == null) return;
        List<String> problems = new ArrayList<>();
        List<EmulationNomination> elected = dossier.getNominations().stream()
                .filter(n -> Boolean.TRUE.equals(n.getIsRecommended()) && n.getUserId() != null && "TITLE_CSTDCS".equals(n.getAwardTitle())).toList();
        if (elected.isEmpty()) return;
        List<String> ids = elected.stream().map(EmulationNomination::getUserId).distinct().toList();
        Map<String, PersonalEvaluation> evalByUser = new HashMap<>();
        personalEvaluationRepository.findByPeriodIdAndUserIdIn(period.getId(), ids).forEach(e -> evalByUser.putIfAbsent(e.getUserId(), e));
        Map<String, String> nameById = new HashMap<>();
        userRepository.findAllById(ids).forEach(u -> { if (u.getFullName() != null) nameById.put(u.getId(), u.getFullName()); });
        for (EmulationNomination n : elected) {
            var e = evalByUser.get(n.getUserId());
            String name = nameById.getOrDefault(n.getUserId(), n.getUserId());
            if (e == null) { problems.add(name + ": không có hồ sơ tự đánh giá"); continue; }
            var v = outcome.cstdcs(e);
            if (!v.eligible()) problems.add(name + ": " + String.join("; ", v.reasons()));
        }
        if (!problems.isEmpty()) throw new AppException(ErrorCode.INVALID_REQUEST,
                "Người đã được bầu CSTĐCS không còn đủ điều kiện sau họp — " + String.join(" | ", problems));
    }

    private int calculateEligibleLdtt(EvaluationPeriod period, Department dept) {
        List<User> staff = userRepository.findByDepartment_Id(dept.getId());
        List<String> userIds = staff.stream().map(User::getId).toList();
        if (userIds.isEmpty()) return 0;

        List<PersonalEvaluation> evals = personalEvaluationRepository.findByPeriodIdAndUserIdIn(period.getId(), userIds);
        if (outcome != null) { outcome.warm(evals); return (int) evals.stream().filter(e -> outcome.ldtt(e).eligible()).count(); }
        return (int) evals.stream()
                .filter(e -> e.getStatus() != null && e.getStatus().isApprovedForEmulation())
                .filter(e -> {
                    AnnualEvaluationRating r = e.getUnitRating() != null ? e.getUnitRating() : e.getSelfRating();
                    return r == AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU || r == AnnualEvaluationRating.HOAN_THANH_XUAT_SAC_NHIEM_VU;
                })
                .filter(e -> e.getRegisteredTitlesJson() != null && e.getRegisteredTitlesJson().contains("TITLE_LDTT_CN"))
                .count();
    }

    private static final java.util.Set<EmulationDossierStatus> FINAL = java.util.EnumSet.of(EmulationDossierStatus.SUBMITTED,
            EmulationDossierStatus.PENDING_COUNCIL_EXCEPTION, EmulationDossierStatus.COUNCIL_APPROVED);
    private static final java.util.regex.Pattern DOC_KEY = java.util.regex.Pattern.compile("MAU_07|MAU_(0102|03|06):[A-Za-z0-9_-]{1,64}|BS:[A-Za-z0-9-]{1,64}:[A-Za-z0-9_-]{1,64}");

    /** Mã tài liệu hợp lệ của bộ hồ sơ (MAU_07, MAU_0102/03/06:&lt;id&gt;, BS:&lt;mẫu&gt;:&lt;chủ&gt;). */
    public static boolean isDocKey(String key) {
        return key != null && DOC_KEY.matcher(key).matches();
    }

    public static java.util.Map<String, String> archivedFiles(EmulationDossier d) {
        if (d.getArchivedFilesJson() == null || d.getArchivedFilesJson().isBlank()) return new java.util.LinkedHashMap<>();
        try {
            return JSON.readValue(d.getArchivedFilesJson(), new com.fasterxml.jackson.core.type.TypeReference<java.util.LinkedHashMap<String, String>>() {});
        } catch (Exception e) {
            return new java.util.LinkedHashMap<>();
        }
    }

    /** Ghi nhận file của bộ hồ sơ đã nộp (đã tải lên kho của đơn vị). Chỉ thêm mã còn thiếu — file đã lưu không bị ghi đè. */
    @Override
    @Transactional
    public java.util.Map<String, String> addArchivedFiles(String dossierId, java.util.Map<String, String> files) {
        EmulationDossier d = dossierRepository.findById(dossierId).orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Không tìm thấy hồ sơ."));
        access.requireDepartment(d.getDepartmentId());
        if (!FINAL.contains(d.getStatus())) throw new AppException(ErrorCode.INVALID_REQUEST, "Hồ sơ chưa nộp.");
        var map = archivedFiles(d);
        if (files != null) files.forEach((doc, key) -> {
            if (doc == null || !DOC_KEY.matcher(doc).matches()) throw new AppException(ErrorCode.INVALID_REQUEST, "Mã tài liệu không hợp lệ: " + doc);
            if (!fit.iuh.evaluation.storage.EvaluationFileStorage.isDossierScanKey(key, d.getDepartmentId()))
                throw new AppException(ErrorCode.INVALID_REQUEST, "Tệp không thuộc hồ sơ của đơn vị.");
            map.putIfAbsent(doc, key);
        });
        try {
            d.setArchivedFilesJson(JSON.writeValueAsString(map));
        } catch (Exception e) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Không ghi nhận được bộ hồ sơ.");
        }
        dossierRepository.save(d);
        return map;
    }

    private EmulationDossierResponseDto toResponseDto(EmulationDossier d, Department dept, EvaluationPeriod period) {
        formValues.loadDossier(d);
        List<EmulationNominationDto> nomDtos = d.getNominations().stream().map(n -> {
            User u = n.getUserId() != null ? userRepository.findById(n.getUserId()).orElse(null) : null;
            return EmulationNominationDto.builder()
                    .id(n.getId())
                    .userId(n.getUserId())
                    .userFullName(u != null ? u.getFullName() : (n.getNominationType() == NominationType.COLLECTIVE ? dept.getDepartmentName() : "—"))
                    .personalId(u != null ? u.getPersonalId() : "")
                    .nominationType(n.getNominationType())
                    .awardTitle(n.getAwardTitle())
                    .isRecommended(n.getIsRecommended())
                    .voteCount(n.getVoteCount())
                    .voteTotal(n.getVoteTotal())
                    .votePercentage(n.getVotePercentage())
                    .note(n.getNote())
                    .build();
        }).toList();

        return EmulationDossierResponseDto.builder()
                .id(d.getId())
                .periodId(period != null ? period.getId() : null)
                .academicYear(period != null ? period.getAcademicYear() : null)
                .periodName(period != null ? period.getName() : null)
                .departmentId(dept != null ? dept.getId() : d.getDepartmentId())
                .departmentName(dept != null ? dept.getDepartmentName() : "")
                .status(d.getStatus())
                .proposalNumber(d.getProposalNumber())
                .proposalDate(d.getProposalDate())
                .unitTitleProposed(d.getUnitTitleProposed())
                .meetingMinutesNumber(d.getMeetingMinutesNumber())
                .meetingDate(d.getMeetingDate())
                .attendeeCount(d.getAttendeeCount())
                .absentCount(d.getAbsentCount())
                .totalEligibleLdtt(d.getTotalEligibleLdtt())
                .cstdcsQuota(d.getCstdcsQuota())
                .cstdcsNominatedCount(d.getCstdcsNominatedCount())
                .isCeilingExceeded(d.getIsCeilingExceeded())
                .hasExceptionExplanation(d.getHasExceptionExplanation())
                .exceptionExplanationText(d.getExceptionExplanationText())
                .exceptionAttachmentUrl(d.getExceptionAttachmentUrl())
                .scannedCollectiveReportUrl(d.getScannedCollectiveReportUrl())
                .scannedProposalUrl(d.getScannedProposalUrl())
                .scannedIndividualMinutesUrl(d.getScannedIndividualMinutesUrl())
                .scannedQualityMinutesUrl(d.getScannedQualityMinutesUrl())
                .scannedMinutesUrl(d.getScannedMinutesUrl())
                .scannedSummaryListUrl(d.getScannedSummaryListUrl())
                .archivedFiles(archivedFiles(d))
                .snapshotKeys(snapshotRepository == null || d.getId() == null ? java.util.List.of() : snapshotRepository.findKeysByDossierId(d.getId()))
                .extraValues(extraValues(d))
                .collectiveReportJson(d.getCollectiveReportJson())
                .councilNote(d.getCouncilNote())
                .leaderName(leaderOf(d.getDepartmentId()).map(User::getFullName).orElse(""))
                .leaderSignature(d.getLeaderSignature())
                .nominations(nomDtos)
                .version(d.getVersion())
                .submittedAt(d.getSubmittedAt())
                .submittedBy(d.getSubmittedBy())
                .createdAt(d.getCreatedAt())
                .updatedAt(d.getUpdatedAt())
                .build();
    }

    private EvaluationPeriod getPeriodById(String id) {
        return periodRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.PERIOD_NOT_FOUND));
    }

    private Department getDepartmentById(String id) {
        return departmentRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.DEPARTMENT_NOT_EXISTED));
    }
}

