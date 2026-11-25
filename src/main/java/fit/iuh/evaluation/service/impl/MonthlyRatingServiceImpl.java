package fit.iuh.evaluation.service.impl;

import fit.iuh.evaluation.dto.MonthlyRatingBatchDto;
import fit.iuh.evaluation.dto.MonthlyRatingImportResultDto;
import fit.iuh.evaluation.dto.MonthlyRatingRequestDto;
import fit.iuh.evaluation.dto.MonthlyRatingResponseDto;
import fit.iuh.evaluation.engine.enums.MonthlyRatingGrade;
import fit.iuh.evaluation.entity.EvaluationPeriod;
import fit.iuh.evaluation.entity.MonthlyRating;
import fit.iuh.evaluation.entity.MonthlyRatingBatch;
import fit.iuh.evaluation.entity.MonthlyRatingBatchItem;
import fit.iuh.evaluation.event.MonthlyRatingBatchRejectedEvent;
import fit.iuh.evaluation.event.MonthlyRatingsPublishedEvent;
import fit.iuh.evaluation.repository.EvaluationPeriodRepository;
import fit.iuh.evaluation.repository.MonthlyRatingBatchRepository;
import fit.iuh.evaluation.repository.MonthlyRatingRepository;
import fit.iuh.evaluation.service.MonthlyRatingService;
import fit.iuh.shared.entity.Department;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.repository.department.DepartmentRepository;
import fit.iuh.shared.repository.user.UserRepository;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.*;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.time.Instant;
import java.util.*;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Điểm xếp loại thi đua hàng tháng (PHASE-09 Giai đoạn 2).
 * <p>
 * Luồng: Thư ký / Quản trị viên Khoa nạp Excel cho đơn vị mình → lô SUBMITTED → Phòng TC-HC xem trước,
 * ban hành (PUBLISHED: chép vào bảng chính thức ees_monthly_ratings) hoặc trả lại (REJECTED).
 * TC-HC / quản trị nạp thì ban hành ngay cho toàn trường. Engine thẩm định chỉ đọc bảng chính thức.
 */
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Slf4j
public class MonthlyRatingServiceImpl implements MonthlyRatingService {

    /** Phòng TC-HC và quản trị: nạp toàn trường, duyệt / ban hành lô. */
    static final Set<String> SCHOOL_ROLES = Set.of("ROLE_ADMIN", "ROLE_QUAN_TRI_VIEN_HE_THONG", "ROLE_ADMIN_TCHC");
    /** Thư ký / Quản trị viên Khoa: nạp cho cán bộ trong đơn vị mình, chờ TC-HC duyệt. */
    static final Set<String> UNIT_HEAD_ROLES = Set.of("ROLE_TRUONG_KHOA", "ROLE_TRUONG_DON_VI");
    static final Set<String> UNIT_ROLES = Set.of("ROLE_TRUONG_KHOA", "ROLE_TRUONG_DON_VI", "ROLE_THU_KY", "ROLE_QUAN_TRI_VIEN_KHOA");

    /**
     * TẠM (2026-11-25, theo yêu cầu chủ dự án): khoa nạp → bản nháp xem lại → khoa tự ban hành, không gửi Phòng TC-HC duyệt.
     * Đã ban hành thì khoá (người đã có điểm không nạp lại được; người chưa có điểm vẫn nạp bổ sung); nạp được đến khi hồ sơ
     * thi đua của khoa hoàn tất; bỏ hạn nạp điểm và mốc chốt danh sách với khoa. Bật lại luồng TC-HC duyệt: false (đồng bộ FE features/evaluation/schoolMode.ts UNIT_DIRECT_RATINGS).
     */
    public static final boolean UNIT_DIRECT_PUBLISH = true;

    EvaluationPeriodRepository periodRepository;
    MonthlyRatingRepository monthlyRatingRepository;
    MonthlyRatingBatchRepository batchRepository;
    UserRepository userRepository;
    DepartmentRepository departmentRepository;
    ApplicationEventPublisher eventPublisher;
    fit.iuh.evaluation.repository.DisciplineRecordRepository disciplineRecordRepository;
    fit.iuh.evaluation.repository.EmulationDossierRepository dossierRepository;

    // =====================================================================
    // NẠP EXCEL
    // =====================================================================

    @Override
    @Transactional
    public MonthlyRatingImportResultDto importRatingsFromExcel(MultipartFile file, String periodId, String createdBy) {
        return importRatingsFromExcel(file, periodId, createdBy, false, false);
    }

    @Override
    @Transactional
    public MonthlyRatingImportResultDto importRatingsFromExcel(MultipartFile file, String periodId, String createdBy, boolean allowAfterFreeze, boolean allowBlank) {
        afterFreezeConfirmed.set(allowAfterFreeze);
        blankConfirmed.set(allowBlank);
        try {
            return importExcel(file, periodId, createdBy);
        } finally {
            afterFreezeConfirmed.remove();
            blankConfirmed.remove();
        }
    }

    private MonthlyRatingImportResultDto importExcel(MultipartFile file, String periodId, String createdBy) {
        if (file == null || file.isEmpty()) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "File import không được để trống");
        }
        try (InputStream inputStream = file.getInputStream()) {
            return importRatingsStream(inputStream, periodId, createdBy, file.getOriginalFilename());
        } catch (AppException ae) {
            throw ae;
        } catch (Exception e) {
            log.error("Lỗi khi đọc file Excel import: {}", e.getMessage(), e);
            throw new AppException(ErrorCode.INTERNAL_SERVER_ERROR, "Không thể đọc dữ liệu từ file Excel: " + e.getMessage());
        }
    }

    @Override
    @Transactional
    public MonthlyRatingImportResultDto importRatingsStream(InputStream inputStream, String periodId, String createdBy) {
        return importRatingsStream(inputStream, periodId, createdBy, null);
    }

    @Override
    @Transactional
    public MonthlyRatingImportResultDto importRatingsStream(InputStream inputStream, String periodId, String createdBy, String sourceFileName) {
        EvaluationPeriod period = periodRepository.findById(periodId)
                .orElseThrow(() -> new AppException(ErrorCode.PERIOD_NOT_FOUND));
        Scope scope = currentScope();
        boolean direct = UNIT_DIRECT_PUBLISH && !scope.school();
        if (direct) requireUnitOpen(period, scope.departmentId());
        else requireRatingsWritable(period, scope.school(), Boolean.TRUE.equals(afterFreezeConfirmed.get()));

        if (!direct && !scope.school() && !batchRepository.findByPeriodIdAndDepartmentIdAndStatus(
                period.getId(), scope.departmentId(), MonthlyRatingBatch.Status.PUBLISHED).isEmpty()) {
            throw new AppException(ErrorCode.INVALID_REQUEST,
                    "Điểm tháng của đơn vị đã được Phòng TC-HC ban hành — liên hệ Phòng TC-HC nếu cần điều chỉnh.");
        }
        if (!scope.school()) {
            requireUnitWindow(period);
            if (!batchRepository.findByPeriodIdAndDepartmentIdAndStatus(period.getId(), scope.departmentId(),
                    MonthlyRatingBatch.Status.SUBMITTED).isEmpty())
                throw new AppException(ErrorCode.INVALID_REQUEST,
                        "Đơn vị đã gửi danh sách xếp loại, đang chờ Phòng TC-HC duyệt — chỉ nạp lại được khi bị trả về.");
            for (MonthlyRatingBatch draft : batchRepository.findByPeriodIdAndDepartmentIdAndStatus(
                    period.getId(), scope.departmentId(), MonthlyRatingBatch.Status.DRAFT))
                if (!createdBy.equals(draft.getSubmittedBy()))
                    throw new AppException(ErrorCode.INVALID_REQUEST, "Lô nháp của đơn vị đang do " + nameOf(draft.getSubmittedBy())
                            + " nạp — chỉ người đó được nạp lại và gửi (Trưởng khoa có thể tiếp quản lô).");
        }

        ParseOutcome parsed = parse(inputStream, period);
        MonthlyRatingImportResultDto result = parsed.result();
        // Có dòng lỗi → không nạp gì; người nạp sửa file theo danh sách lỗi rồi nạp lại (PHASE-11)
        if (!result.getErrors().isEmpty()) {
            result.setSuccessCount(0);
            result.setErrorCount(result.getErrors().size());
            result.setMessage("Có " + result.getErrors().size() + " lỗi — chưa nạp điểm nào. Sửa file theo danh sách lỗi rồi nạp lại.");
            return result;
        }
        // Có ô xếp loại để trống → hỏi người nạp trước (tháng trống ghi "Không xếp loại" khi ban hành)
        if (!result.getBlankStaff().isEmpty() && !Boolean.TRUE.equals(blankConfirmed.get())) {
            result.setNeedsBlankConfirm(true);
            result.setSuccessCount(0);
            result.setMessage("Có " + result.getBlankStaff().size() + " viên chức đang thiếu điểm tháng — xác nhận để nạp.");
            return result;
        }

        // Thư ký Khoa: mọi dòng phải thuộc đơn vị mình — có dòng ngoài đơn vị thì từ chối cả tệp
        if (!scope.school()) {
            List<ParsedRating> outside = parsed.ratings().stream()
                    .filter(p -> !scope.departmentId().equals(departmentOf(p.user())))
                    .toList();
            if (!outside.isEmpty()) {
                outside.stream().map(p -> p.rowNumber() + "|" + p.user().getPersonalId() + "|" + p.user().getFullName()).distinct().forEach(key -> {
                    String[] k = key.split("\\|", 3);
                    result.getErrors().add(MonthlyRatingImportResultDto.RowErrorDto.builder()
                            .rowNumber(Integer.parseInt(k[0])).personalId(k[1]).fullName(k[2])
                            .reason("Cán bộ [" + k[1] + "] không thuộc đơn vị của bạn").build());
                });
                result.setErrorCount(result.getErrors().size());
                result.setSuccessCount(0);
                result.setMessage("Tệp bị từ chối: có " + outside.stream().map(p -> p.user().getId()).distinct().count()
                        + " cán bộ không thuộc đơn vị của bạn. Không có điểm nào được nạp.");
                return result;
            }
        }

        // Điểm đã ban hành là chính thức, không sửa / nạp đè được nữa
        Set<String> published = publishedUsers(period, parsed.fileUsers()); // đã ban hành: khoá
        if (!published.isEmpty()) {
            parsed.ratings().stream().filter(p -> published.contains(p.user().getId()))
                    .map(p -> p.rowNumber() + "|" + p.user().getPersonalId() + "|" + p.user().getFullName()).distinct().forEach(key -> {
                        String[] k = key.split("\\|", 3);
                        result.getErrors().add(MonthlyRatingImportResultDto.RowErrorDto.builder()
                                .rowNumber(Integer.parseInt(k[0])).personalId(k[1]).fullName(k[2])
                                .reason("Cán bộ [" + k[1] + "] đã được ban hành điểm tháng — không sửa được nữa").build());
                    });
            result.setErrorCount(result.getErrors().size());
            result.setSuccessCount(0);
            result.setMessage("Tệp bị từ chối: " + published.size() + " cán bộ đã được ban hành điểm tháng (không sửa được). "
                    + "Bỏ những người này khỏi tệp rồi nạp lại.");
            return result;
        }

        // Gộp trùng (cùng cán bộ, tháng, năm: dòng sau ghi đè dòng trước)
        Map<String, ParsedRating> unique = new LinkedHashMap<>();
        for (ParsedRating p : parsed.ratings()) unique.put(p.user().getId() + "_" + p.month() + "_" + p.year(), p);
        if (unique.isEmpty()) {
            result.setMessage("Không có điểm hợp lệ nào để nạp.");
            return result;
        }

        MonthlyRatingBatch batch = MonthlyRatingBatch.builder()
                .period(period)
                .departmentId(scope.school() ? null : scope.departmentId())
                .status(scope.school() ? MonthlyRatingBatch.Status.PUBLISHED : MonthlyRatingBatch.Status.DRAFT)
                .fileUserIds(writeJson(parsed.fileUsers()))
                .sourceFileName(sourceFileName)
                .itemCount(unique.size())
                .submittedBy(createdBy)
                .submittedAt(Instant.now())
                .build();
        for (ParsedRating p : unique.values()) {
            batch.getItems().add(MonthlyRatingBatchItem.builder().batch(batch).userId(p.user().getId())
                    .month(p.month()).year(p.year()).rating(p.grade()).note(p.note())
                    .disciplineLevel(p.discipline()).disciplineDecision(p.disciplineDecision()).build());
        }

        if (scope.school()) {
            // Lô thư ký đang chờ của các đơn vị trong tệp bị rút — tránh duyệt lô cũ sau đè lên điểm TC-HC vừa nạp
            Set<String> depts = unique.values().stream().map(p -> departmentOf(p.user())).filter(java.util.Objects::nonNull)
                    .collect(Collectors.toSet());
            for (String dept : depts) {
                for (MonthlyRatingBatch pending : batchRepository.findByPeriodIdAndDepartmentIdAndStatus(
                        period.getId(), dept, MonthlyRatingBatch.Status.SUBMITTED)) {
                    pending.setStatus(MonthlyRatingBatch.Status.WITHDRAWN);
                    batchRepository.save(pending);
                }
            }
            batch.setReviewedBy(createdBy);
            batch.setReviewedAt(batch.getSubmittedAt());
            MonthlyRatingBatch saved = batchRepository.save(batch);
            applyToOfficial(saved, createdBy);
            result.setMessage("Đã ban hành " + unique.size() + " điểm tháng.");
            fillBatch(result, saved);
        } else {
            // Nạp lại khi còn nháp: lô nháp cũ của đơn vị bị thay thế (lô đã gửi thì bị chặn ở trên)
            for (MonthlyRatingBatch draft : batchRepository.findByPeriodIdAndDepartmentIdAndStatus(
                    period.getId(), scope.departmentId(), MonthlyRatingBatch.Status.DRAFT)) {
                draft.setStatus(MonthlyRatingBatch.Status.WITHDRAWN);
                batchRepository.save(draft);
            }
            MonthlyRatingBatch saved = batchRepository.save(batch);
            result.setMessage("Danh sách xếp loại đã được lưu nháp (" + unique.size() + " điểm tháng). "
                    + (direct ? "Kiểm tra lại, xác nhận các tháng để trống rồi bấm Xác nhận nạp điểm."
                    : "Kiểm tra lại, xác nhận các tháng để trống rồi gửi cho Phòng TC-HC."));
            fillBatch(result, saved);
        }
        return result;
    }

    // ---- Lô nháp: xác nhận tháng trống, gửi TC-HC ----

    private static final com.fasterxml.jackson.databind.ObjectMapper JSON = new com.fasterxml.jackson.databind.ObjectMapper();
    /** Năm đầu của năm học "2026-2027" → 2026 (T8–T12 thuộc năm này, T1–T7 thuộc năm sau). */
    private static int academicStartYear(EvaluationPeriod period) {
        try { return Integer.parseInt(period.getAcademicYear().split("-")[0].trim()); }
        catch (Exception e) { throw new AppException(ErrorCode.INVALID_REQUEST, "Năm học của đợt không hợp lệ."); }
    }

    /** Thứ tự tháng của năm học (T8 năm trước → T7 năm sau). */
    private static final List<Integer> ACADEMIC_MONTHS = List.of(8, 9, 10, 11, 12, 1, 2, 3, 4, 5, 6, 7);

    private static String writeJson(Object value) {
        try { return JSON.writeValueAsString(value); }
        catch (Exception e) { throw new AppException(ErrorCode.INTERNAL_SERVER_ERROR, "Không ghi được dữ liệu lô."); }
    }

    private static Set<String> fileUsersOf(MonthlyRatingBatch b) {
        if (b.getFileUserIds() == null || b.getFileUserIds().isBlank())
            return b.getItems().stream().map(MonthlyRatingBatchItem::getUserId).collect(Collectors.toCollection(LinkedHashSet::new));
        try { return new LinkedHashSet<>(Arrays.asList(JSON.readValue(b.getFileUserIds(), String[].class))); }
        catch (Exception e) { throw new AppException(ErrorCode.INTERNAL_SERVER_ERROR, "Dữ liệu lô bị hỏng."); }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Map<String, String>> confirmationsOf(MonthlyRatingBatch b) {
        if (b.getMissingConfirmations() == null || b.getMissingConfirmations().isBlank()) return new LinkedHashMap<>();
        try { return JSON.readValue(b.getMissingConfirmations(), LinkedHashMap.class); }
        catch (Exception e) { throw new AppException(ErrorCode.INTERNAL_SERVER_ERROR, "Dữ liệu lô bị hỏng."); }
    }

    /** Tháng để trống của từng người trong tệp (userId → các tháng theo thứ tự năm học). */
    private static Map<String, List<Integer>> missingMonths(MonthlyRatingBatch b) {
        Map<String, Set<Integer>> present = new HashMap<>();
        for (MonthlyRatingBatchItem i : b.getItems()) present.computeIfAbsent(i.getUserId(), k -> new HashSet<>()).add(i.getMonth());
        Map<String, List<Integer>> out = new LinkedHashMap<>();
        for (String userId : fileUsersOf(b)) {
            Set<Integer> has = present.getOrDefault(userId, Set.of());
            List<Integer> gaps = ACADEMIC_MONTHS.stream().filter(m -> !has.contains(m)).toList();
            if (!gaps.isEmpty()) out.put(userId, gaps);
        }
        return out;
    }

    private static int unconfirmed(MonthlyRatingBatch b) {
        Map<String, Map<String, String>> ok = confirmationsOf(b);
        return (int) missingMonths(b).keySet().stream().filter(u -> !ok.containsKey(u)).count();
    }

    /** Thư ký / QTV khoa nạp, xác nhận và gửi đến hạn nạp điểm tháng; sau đó chỉ Phòng TC-HC xử lý (nạp thay). */
    private static void requireUnitWindow(EvaluationPeriod period) {
        if (UNIT_DIRECT_PUBLISH) return; // khoa nạp trực tiếp: khoá theo hồ sơ đơn vị (requireUnitOpen), không theo hạn nạp
        if (period.getRatingDeadline() != null && !new java.util.Date().before(period.getRatingDeadline()))
            throw new AppException(ErrorCode.INVALID_REQUEST, "Đã quá hạn nạp điểm tháng của đơn vị ("
                    + fit.iuh.evaluation.policy.DossierWindowPolicy.format(period.getRatingDeadline())
                    + ") — liên hệ Phòng TC-HC.");
    }

    /** Khoa nạp trực tiếp: đợt đang phát hành / mở và hồ sơ thi đua của khoa chưa nộp lên Trường. */
    private void requireUnitOpen(EvaluationPeriod period, String departmentId) {
        if (period.getStatus() != fit.iuh.evaluation.entity.enums.PeriodStatus.OPEN
                && period.getStatus() != fit.iuh.evaluation.entity.enums.PeriodStatus.PREPARING)
            throw new AppException(ErrorCode.INVALID_REQUEST, "Đợt đánh giá chưa phát hành hoặc đã đóng — không nạp hoặc sửa điểm tháng.");
        if (dossierRepository == null || departmentId == null) return;
        dossierRepository.findByPeriodIdAndDepartmentId(period.getId(), departmentId)
                .filter(d -> d.getStatus() != fit.iuh.evaluation.entity.enums.EmulationDossierStatus.DRAFT
                        && d.getStatus() != fit.iuh.evaluation.entity.enums.EmulationDossierStatus.RETURNED)
                .ifPresent(d -> { throw new AppException(ErrorCode.INVALID_REQUEST,
                        "Hồ sơ thi đua của đơn vị đã nộp lên Trường — không nạp / sửa điểm tháng nữa."); });
    }

    private MonthlyRatingBatch draftBatch(String batchId) {
        MonthlyRatingBatch batch = batchForCurrentUser(batchId);
        if (batch.getStatus() != MonthlyRatingBatch.Status.DRAFT)
            throw new AppException(ErrorCode.INVALID_REQUEST, "Lô không còn ở trạng thái nháp — không sửa được.");
        String me = SecurityContextHolder.getContext().getAuthentication().getName();
        if (!me.equals(batch.getSubmittedBy()))
            throw new AppException(ErrorCode.UNAUTHORIZED, "Lô nháp do " + nameOf(batch.getSubmittedBy())
                    + " nạp — chỉ người đó được xác nhận và gửi (Trưởng khoa có thể tiếp quản lô).");
        return batch;
    }

    /** Trưởng khoa / trưởng đơn vị tiếp quản lô nháp của đơn vị (người nạp vắng mặt); người nạp cũ được báo. */
    @Override
    @Transactional
    public MonthlyRatingBatchDto takeOverBatch(String batchId, String actorId) {
        MonthlyRatingBatch batch = batchForCurrentUser(batchId);
        if (batch.getStatus() != MonthlyRatingBatch.Status.DRAFT)
            throw new AppException(ErrorCode.INVALID_REQUEST, "Chỉ tiếp quản được lô đang nháp.");
        if (!hasAny(SecurityContextHolder.getContext().getAuthentication(), UNIT_HEAD_ROLES))
            throw new AppException(ErrorCode.UNAUTHORIZED, "Chỉ Trưởng khoa / trưởng đơn vị được tiếp quản lô.");
        requireUnitWindow(batch.getPeriod());
        String previous = batch.getSubmittedBy();
        if (actorId.equals(previous)) return toDto(batch, new HashMap<>(), true);
        batch.setSubmittedBy(actorId);
        MonthlyRatingBatch saved = batchRepository.save(batch);
        userRepository.findByPersonalId(previous).ifPresent(old -> eventPublisher.publishEvent(
                fit.iuh.evaluation.event.NotifyEvent.toUsers(List.of(old.getId()), "RATING_IMPORT_REQUESTED",
                        "Lô điểm tháng đã được tiếp quản", nameOf(actorId) + " đã tiếp quản lô điểm tháng nháp bạn nạp ("
                                + batch.getPeriod().getName() + "); bạn không còn sửa / gửi lô này.",
                        "/admin/monthly-ratings", "BATCH_TAKEOVER:" + batch.getId() + ":" + actorId)));
        return toDto(saved, new HashMap<>(), true);
    }

    private String nameOf(String personalId) {
        return personalId == null ? "người khác"
                : userRepository.findByPersonalId(personalId).map(User::getFullName).orElse(personalId);
    }

    private static boolean ratingDeadlinePassed(EvaluationPeriod period) {
        return period.getRatingDeadline() != null && !new java.util.Date().before(period.getRatingDeadline());
    }

    @Override
    @Transactional
    public MonthlyRatingBatchDto confirmMissing(String batchId, List<String> userIds, boolean confirmed, String actorId) {
        MonthlyRatingBatch batch = draftBatch(batchId);
        requireUnitWindow(batch.getPeriod());
        Map<String, List<Integer>> missing = missingMonths(batch);
        Map<String, Map<String, String>> ok = confirmationsOf(batch);
        Collection<String> targets = userIds == null || userIds.isEmpty() ? missing.keySet() : userIds;
        for (String userId : targets) {
            if (!missing.containsKey(userId)) continue;
            if (confirmed) ok.put(userId, Map.of("by", actorId, "at", Instant.now().toString()));
            else ok.remove(userId);
        }
        batch.setMissingConfirmations(writeJson(ok));
        return toDto(batchRepository.save(batch), new HashMap<>(), true);
    }

    @Override
    @Transactional
    public MonthlyRatingBatchDto submitBatch(String batchId, String actorId) {
        MonthlyRatingBatch batch = draftBatch(batchId);
        requireUnitWindow(batch.getPeriod());
        if (UNIT_DIRECT_PUBLISH) requireUnitOpen(batch.getPeriod(), batch.getDepartmentId());
        int left = unconfirmed(batch);
        if (left > 0)
            throw new AppException(ErrorCode.INVALID_REQUEST, "Còn " + left + " người có tháng để trống chưa được xác nhận "
                    + "— sửa file và nạp lại nếu thiếu dữ liệu, hoặc xác nhận \"không được đánh giá\".");
        if (UNIT_DIRECT_PUBLISH) {
            // khoa tự ban hành: chép vào bảng chính thức; người đã có điểm ban hành thì không ghi đè (khoá)
            if (!publishedUsers(batch.getPeriod(), fileUsersOf(batch)).isEmpty())
                throw new AppException(ErrorCode.INVALID_REQUEST, "Có viên chức trong lô đã được ban hành điểm tháng (không sửa được nữa) — bỏ những người này khỏi file rồi nạp lại.");
            applyToOfficial(batch, actorId);
            batch.setStatus(MonthlyRatingBatch.Status.PUBLISHED);
            batch.setReviewedBy(actorId);
            batch.setReviewedAt(Instant.now());
            return toDto(batchRepository.save(batch), new HashMap<>(), true);
        }
        batch.setStatus(MonthlyRatingBatch.Status.SUBMITTED);
        batch.setSubmittedBy(actorId);
        batch.setSubmittedAt(Instant.now());
        MonthlyRatingBatch saved = batchRepository.save(batch);
        String unit = departmentRepository == null || saved.getDepartmentId() == null ? "" : departmentRepository.findById(saved.getDepartmentId())
                .map(d -> " — " + d.getDepartmentName()).orElse("");
        eventPublisher.publishEvent(fit.iuh.evaluation.event.NotifyEvent.to(fit.iuh.evaluation.event.NotifyEvent.Audience.ROLE,
                "ADMIN_TCHC", "MONTHLY_RATING_BATCH_SUBMITTED", "Lô điểm tháng chờ duyệt" + unit,
                "Đơn vị đã gửi " + saved.getItems().size() + " điểm tháng (" + saved.getPeriod().getName() + "). Vui lòng kiểm tra và ban hành hoặc trả lại.",
                "/admin/monthly-ratings", "BATCH_SUBMITTED:" + saved.getId()));
        return toDto(saved, new HashMap<>(), true);
    }

    private static void fillBatch(MonthlyRatingImportResultDto result, MonthlyRatingBatch batch) {
        result.setBatchId(batch.getId());
        result.setBatchStatus(batch.getStatus());
    }

    // =====================================================================
    // LÔ NẠP ĐIỂM: XEM, BAN HÀNH, TRẢ LẠI
    // =====================================================================

    @Override
    @Transactional(readOnly = true)
    public List<MonthlyRatingBatchDto> listBatches(String periodId) {
        Scope scope = currentScope();
        List<MonthlyRatingBatch> batches = scope.school()
                ? batchRepository.findByPeriodIdOrderBySubmittedAtDesc(periodId)
                : batchRepository.findByPeriodIdAndDepartmentIdOrderBySubmittedAtDesc(periodId, scope.departmentId());
        Map<String, String> deptNames = new HashMap<>();
        return batches.stream().map(b -> toDto(b, deptNames, false)).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public MonthlyRatingBatchDto getBatch(String batchId) {
        MonthlyRatingBatch batch = batchForCurrentUser(batchId);
        return toDto(batch, new HashMap<>(), true);
    }

    @Override
    @Transactional
    public MonthlyRatingBatchDto publishBatch(String batchId, String actorId) {
        return publishBatch(batchId, actorId, false);
    }

    @Override
    @Transactional
    public MonthlyRatingBatchDto publishBatch(String batchId, String actorId, boolean allowAfterFreeze) {
        requireSchool();
        MonthlyRatingBatch found = batchRepository.findById(batchId)
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Không tìm thấy lô điểm tháng."));
        // lô nháp khoa chưa kịp gửi: sau hạn nạp điểm TC-HC xem và ban hành luôn (TC-HC chịu trách nhiệm thay xác nhận)
        boolean lateDraft = found.getStatus() == MonthlyRatingBatch.Status.DRAFT && ratingDeadlinePassed(found.getPeriod());
        MonthlyRatingBatch batch = lateDraft ? found : submittedBatch(batchId);
        if (!publishedUsers(batch.getPeriod(), fileUsersOf(batch)).isEmpty())
            throw new AppException(ErrorCode.INVALID_REQUEST, "Có cán bộ trong lô đã được ban hành điểm tháng (không sửa được nữa) — trả lại để đơn vị bỏ những người này.");
        requireRatingsWritable(batch.getPeriod(), true, allowAfterFreeze);
        applyToOfficial(batch, actorId);
        batch.setStatus(MonthlyRatingBatch.Status.PUBLISHED);
        batch.setReviewedBy(actorId);
        batch.setReviewedAt(Instant.now());
        userRepository.findByPersonalId(batch.getSubmittedBy()).ifPresent(submitter -> eventPublisher.publishEvent(
                fit.iuh.evaluation.event.NotifyEvent.toUsers(List.of(submitter.getId()), "MONTHLY_RATING_PUBLISHED",
                        "Lô điểm tháng đã được ban hành", "Phòng TC-HC đã ban hành " + batch.getItems().size()
                                + " điểm tháng của lô bạn gửi (" + batch.getPeriod().getName() + ").",
                        "/admin/monthly-ratings", "BATCH_PUBLISHED:" + batch.getId())));
        return toDto(batchRepository.save(batch), new HashMap<>(), false);
    }

    @Override
    @Transactional
    public MonthlyRatingBatchDto rejectBatch(String batchId, String reason, String actorId) {
        requireSchool();
        if (reason == null || reason.isBlank()) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Bắt buộc nhập lý do trả lại.");
        }
        MonthlyRatingBatch batch = submittedBatch(batchId);
        if (ratingDeadlinePassed(batch.getPeriod()))
            throw new AppException(ErrorCode.INVALID_REQUEST, "Đã quá hạn nạp điểm của khoa — không trả về được nữa. "
                    + "Ban hành lô, hoặc sửa file và nạp thay.");
        batch.setStatus(MonthlyRatingBatch.Status.REJECTED);
        batch.setRejectReason(reason.trim());
        batch.setReviewedBy(actorId);
        batch.setReviewedAt(Instant.now());
        MonthlyRatingBatch saved = batchRepository.save(batch);
        eventPublisher.publishEvent(new MonthlyRatingBatchRejectedEvent(saved.getId(), saved.getPeriod().getId(),
                saved.getDepartmentId(), saved.getSubmittedBy(), saved.getRejectReason()));
        return toDto(saved, new HashMap<>(), false);
    }

    /** Chép điểm của lô vào bảng chính thức (ghi đè điểm cũ cùng cán bộ / tháng) và phát sự kiện ban hành. */
    private void applyToOfficial(MonthlyRatingBatch batch, String actorId) {
        EvaluationPeriod period = batch.getPeriod();
        Map<String, MonthlyRating> official = new HashMap<>();
        for (MonthlyRating r : monthlyRatingRepository.findByPeriodId(period.getId())) {
            official.put(r.getUserId() + "_" + r.getMonth() + "_" + r.getYear(), r);
        }
        List<MonthlyRating> toSave = new ArrayList<>();
        Set<String> userIds = new LinkedHashSet<>();
        for (MonthlyRatingBatchItem item : batch.getItems()) {
            MonthlyRating rating = official.computeIfAbsent(item.getUserId() + "_" + item.getMonth() + "_" + item.getYear(),
                    k -> MonthlyRating.builder().userId(item.getUserId()).period(period)
                            .month(item.getMonth()).year(item.getYear()).createdBy(actorId).build());
            rating.setRating(item.getRating());
            if (item.getNote() != null && !item.getNote().isBlank()) rating.setNote(item.getNote());
            toSave.add(rating);
            userIds.add(item.getUserId());
        }
        // Tệp mới thay toàn bộ 12 tháng của những người có trong tệp: ô trống = tháng KHÔNG được đánh giá (đã được
        // đơn vị xác nhận) → ghi "Không xếp loại" — phân biệt với tháng chưa nạp (không có dòng, engine coi là chờ dữ liệu)
        Set<String> fileUsers = fileUsersOf(batch);
        Map<String, List<Integer>> gaps = missingMonths(batch);
        int startYear = academicStartYear(period);
        for (String userId : fileUsers) {
            for (Integer m : gaps.getOrDefault(userId, List.of())) {
                int y = m >= 8 ? startYear : startYear + 1;
                MonthlyRating rating = official.computeIfAbsent(userId + "_" + m + "_" + y,
                        k -> MonthlyRating.builder().userId(userId).period(period).month(m).year(y).createdBy(actorId).build());
                rating.setRating(MonthlyRatingGrade.KHONG_XEP_LOAI);
                rating.setNote("Không được đánh giá (đơn vị xác nhận)");
                toSave.add(rating);
            }
        }
        monthlyRatingRepository.saveAll(toSave);
        userIds.addAll(fileUsers);
        syncDisciplines(batch, period, actorId, userIds);
        eventPublisher.publishEvent(new MonthlyRatingsPublishedEvent(batch.getId(), period.getId(), batch.getDepartmentId(), userIds));
    }

    /**
     * Kỷ luật nạp cùng điểm tháng (PHASE-16): khi ban hành, thay toàn bộ kỷ luật nguồn MONTHLY_IMPORT của những người trong lô
     * (trong đợt) bằng kỷ luật của lô — dòng không ghi kỷ luật = không bị kỷ luật. Kỷ luật nhập theo cách khác giữ nguyên.
     */
    private void syncDisciplines(MonthlyRatingBatch batch, EvaluationPeriod period, String actorId, Set<String> userIds) {
        if (disciplineRecordRepository == null || userIds.isEmpty()) return;
        disciplineRecordRepository.deleteByPeriodIdAndSourceAndUserIdIn(period.getId(), fit.iuh.evaluation.entity.DisciplineRecord.SOURCE_MONTHLY_IMPORT, userIds);
        List<MonthlyRatingBatchItem> withDiscipline = batch.getItems().stream().filter(i -> i.getDisciplineLevel() != null).toList();
        if (withDiscipline.isEmpty()) return;
        Map<String, User> users = userRepository.findAllById(withDiscipline.stream().map(MonthlyRatingBatchItem::getUserId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(User::getId, Function.identity(), (x, y) -> x));
        disciplineRecordRepository.saveAll(withDiscipline.stream().map(i -> fit.iuh.evaluation.entity.DisciplineRecord.builder()
                .userId(i.getUserId()).departmentId(users.get(i.getUserId()) == null ? null : departmentOf(users.get(i.getUserId())))
                .decisionNumber(i.getDisciplineDecision() == null ? "—" : i.getDisciplineDecision())
                .disciplineLevel(i.getDisciplineLevel())
                .effectiveFrom(java.time.LocalDate.of(i.getYear(), i.getMonth(), 1))
                .reason("Nạp cùng điểm tháng" + (batch.getSourceFileName() == null ? "" : " (" + batch.getSourceFileName() + ")"))
                .createdBy(actorId)
                .source(fit.iuh.evaluation.entity.DisciplineRecord.SOURCE_MONTHLY_IMPORT).periodId(period.getId())
                .build()).toList());
    }

    /** Người trong danh sách đã có điểm chính thức của đợt (đã ban hành → khoá). */
    private Set<String> publishedUsers(EvaluationPeriod period, Collection<String> userIds) {
        if (userIds == null || userIds.isEmpty()) return Set.of();
        return monthlyRatingRepository.findByUserIdInAndPeriodIdOrderByMonthAsc(userIds, period.getId()).stream()
                .map(MonthlyRating::getUserId).collect(Collectors.toSet());
    }

    /**
     * TC-HC sửa một ô của lô trước khi ban hành (lô chờ duyệt, hoặc lô nháp quá hạn): rating null = để trống tháng
     * (ban hành ghi Không xếp loại). Kỷ luật gắn với tháng như trong tệp.
     */
    @Override
    @Transactional
    public MonthlyRatingBatchDto editBatchCell(String batchId, String userId, int month, MonthlyRatingGrade rating,
                                               fit.iuh.evaluation.engine.enums.DisciplineSeverity discipline, String disciplineDecision) {
        MonthlyRatingBatch batch = editableBatch(batchId, userId, month);
        // TC-HC chỉ sửa A/B/C/D hoặc để trống tháng
        if (rating != null && rating.getLevel() == 0) throw new AppException(ErrorCode.INVALID_REQUEST, "Chỉ sửa xếp loại A, B, C, D hoặc để trống tháng.");
        if (rating == null && discipline != null) throw new AppException(ErrorCode.INVALID_REQUEST, "Tháng để trống không ghi kỷ luật được.");
        int year = month >= 8 ? academicStartYear(batch.getPeriod()) : academicStartYear(batch.getPeriod()) + 1;
        MonthlyRatingBatchItem item = batch.getItems().stream()
                .filter(i -> i.getUserId().equals(userId) && i.getMonth() == month).findFirst().orElse(null);
        if (rating == null) {
            if (item != null) batch.getItems().remove(item);
        } else {
            if (item == null) {
                item = MonthlyRatingBatchItem.builder().batch(batch).userId(userId).month(month).year(year).build();
                batch.getItems().add(item);
            }
            item.setRating(rating);
            item.setDisciplineLevel(discipline);
            item.setDisciplineDecision(discipline == null || disciplineDecision == null || disciplineDecision.isBlank() ? null : disciplineDecision.trim());
        }
        batch.setItemCount(batch.getItems().size());
        return toDto(batchRepository.save(batch), new HashMap<>(), true);
    }

    /** TC-HC sửa kỷ luật của một cán bộ trong lô (một mức, gắn với một tháng có xếp loại); level null / NONE = không kỷ luật. */
    @Override
    @Transactional
    public MonthlyRatingBatchDto editBatchDiscipline(String batchId, String userId, int month,
                                                     fit.iuh.evaluation.engine.enums.DisciplineSeverity level, String decision) {
        MonthlyRatingBatch batch = editableBatch(batchId, userId, month);
        boolean none = level == null || level == fit.iuh.evaluation.engine.enums.DisciplineSeverity.NONE;
        MonthlyRatingBatchItem target = batch.getItems().stream()
                .filter(i -> i.getUserId().equals(userId) && i.getMonth() == month).findFirst().orElse(null);
        if (!none && target == null) throw new AppException(ErrorCode.INVALID_REQUEST, "Tháng kỷ luật phải là tháng có xếp loại.");
        batch.getItems().stream().filter(i -> i.getUserId().equals(userId)).forEach(i -> {
            i.setDisciplineLevel(null);
            i.setDisciplineDecision(null);
        });
        if (!none) {
            target.setDisciplineLevel(level);
            target.setDisciplineDecision(decision == null || decision.isBlank() ? null : decision.trim());
        }
        return toDto(batchRepository.save(batch), new HashMap<>(), true);
    }

    /** Lô TC-HC được sửa: chờ duyệt, hoặc nháp đã quá hạn nạp điểm (đã ban hành thì khoá). */
    private MonthlyRatingBatch editableBatch(String batchId, String userId, int month) {
        requireSchool();
        MonthlyRatingBatch batch = batchRepository.findById(batchId)
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Không tìm thấy lô điểm tháng."));
        boolean editable = batch.getStatus() == MonthlyRatingBatch.Status.SUBMITTED
                || batch.getStatus() == MonthlyRatingBatch.Status.DRAFT && ratingDeadlinePassed(batch.getPeriod());
        if (!editable) throw new AppException(ErrorCode.INVALID_REQUEST, "Chỉ sửa được lô đang chờ duyệt (hoặc lô nháp đã quá hạn) — lô đã ban hành không sửa được.");
        if (!ACADEMIC_MONTHS.contains(month)) throw new AppException(ErrorCode.INVALID_REQUEST, "Tháng không hợp lệ.");
        if (!fileUsersOf(batch).contains(userId)) throw new AppException(ErrorCode.INVALID_REQUEST, "Cán bộ không có trong lô.");
        return batch;
    }

    private MonthlyRatingBatch submittedBatch(String batchId) {
        MonthlyRatingBatch batch = batchRepository.findById(batchId)
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Không tìm thấy lô điểm tháng."));
        if (batch.getStatus() != MonthlyRatingBatch.Status.SUBMITTED) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Lô đang ở trạng thái " + batch.getStatus() + ", chỉ lô chờ duyệt mới được xử lý.");
        }
        return batch;
    }

    private MonthlyRatingBatch batchForCurrentUser(String batchId) {
        Scope scope = currentScope();
        MonthlyRatingBatch batch = batchRepository.findById(batchId)
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Không tìm thấy lô điểm tháng."));
        if (!scope.school() && !scope.departmentId().equals(batch.getDepartmentId())) {
            throw new AppException(ErrorCode.UNAUTHORIZED, "Chỉ xem được lô của đơn vị mình.");
        }
        return batch;
    }

    private MonthlyRatingBatchDto toDto(MonthlyRatingBatch b, Map<String, String> deptNames, boolean withItems) {
        String deptName = b.getDepartmentId() == null ? "Toàn trường"
                : deptNames.computeIfAbsent(b.getDepartmentId(), id -> departmentRepository.findById(id)
                        .map(Department::getDepartmentName).orElse(id));
        List<MonthlyRatingResponseDto> items = null;
        if (withItems) {
            Map<String, User> users = userRepository.findAllById(b.getItems().stream().map(MonthlyRatingBatchItem::getUserId).collect(Collectors.toSet()))
                    .stream().collect(Collectors.toMap(User::getId, Function.identity(), (x, y) -> x));
            items = b.getItems().stream()
                    .sorted(Comparator.comparing(MonthlyRatingBatchItem::getUserId).thenComparing(MonthlyRatingBatchItem::getYear).thenComparing(MonthlyRatingBatchItem::getMonth))
                    .map(i -> {
                        User u = users.get(i.getUserId());
                        return MonthlyRatingResponseDto.builder().id(i.getId()).userId(i.getUserId())
                                .personalId(u != null ? u.getPersonalId() : "").fullName(u != null ? u.getFullName() : "")
                                .periodId(b.getPeriod().getId()).month(i.getMonth()).year(i.getYear())
                                .rating(i.getRating()).note(i.getNote())
                                .disciplineLevel(i.getDisciplineLevel() == null ? null : i.getDisciplineLevel().name())
                                .disciplineDecision(i.getDisciplineDecision()).build();
                    }).toList();
        }
        List<MonthlyRatingBatchDto.MissingMonths> missingRows = null;
        List<String> notInFile = null;
        Map<String, List<Integer>> gaps = missingMonths(b);
        Map<String, Map<String, String>> ok = confirmationsOf(b);
        if (withItems) {
            Map<String, User> people = userRepository.findAllById(gaps.keySet()).stream()
                    .collect(Collectors.toMap(User::getId, Function.identity(), (x, y) -> x));
            missingRows = gaps.entrySet().stream().map(e -> {
                User u = people.get(e.getKey());
                Map<String, String> c = ok.get(e.getKey());
                return MonthlyRatingBatchDto.MissingMonths.builder().userId(e.getKey())
                        .personalId(u != null ? u.getPersonalId() : "").fullName(u != null ? u.getFullName() : "")
                        .months(e.getValue()).confirmed(c != null)
                        .confirmedBy(c != null ? c.get("by") : null).confirmedAt(c != null ? c.get("at") : null).build();
            }).toList();
            if (b.getDepartmentId() != null) {
                Set<String> inFile = fileUsersOf(b);
                notInFile = userRepository.findByDepartment_Id(b.getDepartmentId()).stream()
                        .filter(User::isUnitMember).filter(u -> !inFile.contains(u.getId()))
                        .map(u -> u.getPersonalId() + " — " + u.getFullName()).toList();
            }
        }
        return MonthlyRatingBatchDto.builder()
                .missing(missingRows).notInFile(notInFile)
                .unconfirmedCount((int) gaps.keySet().stream().filter(u -> !ok.containsKey(u)).count())
                .id(b.getId()).periodId(b.getPeriod().getId())
                .departmentId(b.getDepartmentId()).departmentName(deptName)
                .status(b.getStatus()).sourceFileName(b.getSourceFileName())
                .itemCount(b.getItemCount())
                .staffCount((int) b.getItems().stream().map(MonthlyRatingBatchItem::getUserId).distinct().count())
                .submittedBy(b.getSubmittedBy()).submittedByName(nameOf(b.getSubmittedBy())).submittedAt(b.getSubmittedAt())
                .reviewedBy(b.getReviewedBy()).reviewedAt(b.getReviewedAt()).rejectReason(b.getRejectReason())
                .items(items)
                .build();
    }

    // =====================================================================
    // ĐIỂM CHÍNH THỨC
    // =====================================================================

    @Override
    @Transactional(readOnly = true)
    public List<MonthlyRatingResponseDto> getRatingsByPeriodAndUser(String periodId, String userId) {
        User user = userRepository.findById(userId)
                .or(() -> userRepository.findByPersonalId(userId))
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND, "Mã nhân sự [" + userId + "] không tồn tại trong hệ thống IUH"));
        Scope scope = currentScope();
        if (!scope.school() && !scope.departmentId().equals(departmentOf(user))) {
            throw new AppException(ErrorCode.UNAUTHORIZED, "Chỉ xem được điểm của cán bộ trong đơn vị mình.");
        }
        return monthlyRatingRepository.findByUserIdAndPeriodIdOrderByMonthAsc(user.getId(), periodId).stream()
                .map(r -> toDto(r, user, periodId)).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<MonthlyRatingResponseDto> getRatingsByPeriod(String periodId) {
        Scope scope = currentScope();
        Map<String, User> userMap = new HashMap<>();
        List<MonthlyRating> ratings;
        if (scope.school()) {
            ratings = monthlyRatingRepository.findByPeriodId(periodId);
        } else {
            userRepository.findByDepartment_Id(scope.departmentId()).forEach(u -> userMap.put(u.getId(), u));
            ratings = userMap.isEmpty() ? List.of()
                    : monthlyRatingRepository.findByUserIdInAndPeriodIdOrderByMonthAsc(userMap.keySet(), periodId);
        }
        return ratings.stream().map(r -> {
            User u = userMap.computeIfAbsent(r.getUserId(), id -> userRepository.findById(id).orElse(null));
            return toDto(r, u, periodId);
        }).toList();
    }

    @Override
    @Transactional
    public MonthlyRatingResponseDto saveRating(MonthlyRatingRequestDto request, String actorId) {
        return saveRating(request, actorId, false);
    }

    @Override
    @Transactional
    public MonthlyRatingResponseDto saveRating(MonthlyRatingRequestDto request, String actorId, boolean allowAfterFreeze) {
        EvaluationPeriod period = periodRepository.findById(request.getPeriodId())
                .orElseThrow(() -> new AppException(ErrorCode.PERIOD_NOT_FOUND));
        requireRatingsWritable(period, true, allowAfterFreeze);

        User user = userRepository.findById(request.getUserId())
                .or(() -> userRepository.findByPersonalId(request.getUserId()))
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND, "Mã nhân sự [" + request.getUserId() + "] không tồn tại trong hệ thống IUH"));

        if (monthlyRatingRepository.findByUserIdAndPeriodIdAndMonthAndYear(user.getId(), period.getId(), request.getMonth(), request.getYear()).isPresent())
            throw new AppException(ErrorCode.INVALID_REQUEST, "Điểm tháng đã ban hành — không sửa được nữa.");
        MonthlyRating rating = monthlyRatingRepository
                .findByUserIdAndPeriodIdAndMonthAndYear(user.getId(), period.getId(), request.getMonth(), request.getYear())
                .orElseGet(() -> MonthlyRating.builder()
                        .userId(user.getId())
                        .period(period)
                        .month(request.getMonth())
                        .year(request.getYear())
                        .createdBy(actorId)
                        .build());

        rating.setRating(request.getRating());
        rating.setNote(request.getNote());
        return toDto(monthlyRatingRepository.save(rating), user, period.getId());
    }

    private static MonthlyRatingResponseDto toDto(MonthlyRating r, User u, String periodId) {
        return MonthlyRatingResponseDto.builder()
                .id(r.getId())
                .userId(r.getUserId())
                .personalId(u != null ? u.getPersonalId() : "")
                .fullName(u != null ? u.getFullName() : "")
                .departmentId(u != null ? departmentOf(u) : null)
                .periodId(periodId)
                .month(r.getMonth())
                .year(r.getYear())
                .rating(r.getRating())
                .note(r.getNote())
                .build();
    }

    // =====================================================================
    // PHÂN QUYỀN THEO ĐƠN VỊ
    // =====================================================================

    /** Phạm vi của người đang thao tác: toàn trường (TC-HC / quản trị) hoặc một đơn vị (Thư ký / QTV Khoa). */
    /** Xác nhận "vẫn nạp sau khi chốt danh sách" của lần nạp Excel hiện tại (truyền qua importRatingsStream). */
    private static final ThreadLocal<Boolean> afterFreezeConfirmed = new ThreadLocal<>();
    /** Xác nhận "vẫn nạp dù có ô xếp loại để trống" của lần nạp Excel hiện tại. */
    private static final ThreadLocal<Boolean> blankConfirmed = new ThreadLocal<>();

    /**
     * Điểm tháng chỉ được nạp / sửa khi đợt đang mở. Sau hạn duyệt hồ sơ (danh sách bình xét đã chốt, đơn vị có thể đã
     * họp và bỏ phiếu) điểm tháng thay đổi sẽ làm thay đổi điều kiện LĐTT / CSTĐCS → chỉ TC-HC, và phải xác nhận rõ ràng.
     */
    static void requireRatingsWritable(EvaluationPeriod period, boolean school, boolean allowAfterFreeze) {
        if (period.getStatus() != fit.iuh.evaluation.entity.enums.PeriodStatus.OPEN
                && period.getStatus() != fit.iuh.evaluation.entity.enums.PeriodStatus.PREPARING) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Đợt đánh giá chưa phát hành hoặc đã đóng — không nạp hoặc sửa điểm tháng.");
        }
        if (!fit.iuh.evaluation.policy.DossierWindowPolicy.isListFrozen(period, new java.util.Date())) return;
        String at = fit.iuh.evaluation.policy.DossierWindowPolicy.format(fit.iuh.evaluation.policy.DossierWindowPolicy.reviewDeadline(period));
        if (!school) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Danh sách bình xét đã chốt lúc " + at
                    + " — thư ký đơn vị không nạp điểm tháng nữa; liên hệ Phòng TC-HC nếu cần điều chỉnh.");
        }
        if (!allowAfterFreeze) {
            throw new AppException(ErrorCode.RATINGS_AFTER_LIST_FROZEN, "Danh sách bình xét đã chốt lúc " + at
                    + ". Thay đổi điểm tháng sẽ làm thay đổi điều kiện LĐTT / CSTĐCS mà đơn vị có thể đã dùng khi họp bỏ phiếu.");
        }
        log.warn("Điểm tháng của đợt {} được thay đổi SAU khi chốt danh sách bình xét ({}), có xác nhận của TC-HC.", period.getId(), at);
    }

    private record Scope(boolean school, String departmentId) {
    }

    private Scope currentScope() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (hasAny(auth, SCHOOL_ROLES)) return new Scope(true, null);
        if (hasAny(auth, UNIT_ROLES)) {
            User me = userRepository.findByPersonalId(auth.getName())
                    .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));
            String dept = departmentOf(me);
            if (dept == null) throw new AppException(ErrorCode.UNAUTHORIZED, "Tài khoản chưa được gán đơn vị, không thể nạp điểm.");
            return new Scope(false, dept);
        }
        throw new AppException(ErrorCode.UNAUTHORIZED, "Không có quyền thao tác điểm xếp loại tháng.");
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] templateForCurrentUser(InputStream base) {
        Scope scope = currentScope();
        List<User> staff = (scope.school() ? userRepository.findAll() : userRepository.findByDepartment_Id(scope.departmentId())).stream()
                .filter(User::isUnitMember).filter(u -> u.getDepartment() != null)
                .sorted(Comparator.comparing((User u) -> Objects.toString(u.getDepartment().getDepartmentName(), ""))
                        .thenComparing(u -> Objects.toString(u.getFullName(), "")))
                .toList();
        try (Workbook wb = WorkbookFactory.create(base); var out = new java.io.ByteArrayOutputStream()) {
            Sheet sheet = wb.getSheetAt(0);
            Row header = sheet.getRow(0);
            int cols = header == null ? 19 : header.getLastCellNum();
            // kiểu ô của dòng dữ liệu mẫu cũ (viền, căn giữa) dùng lại cho dòng mới; rồi xoá dữ liệu mẫu
            Row sample = sheet.getRow(1);
            CellStyle[] styles = new CellStyle[cols];
            for (int c = 0; c < cols; c++) styles[c] = sample == null || sample.getCell(c) == null ? null : sample.getCell(c).getCellStyle();
            for (int r = sheet.getLastRowNum(); r >= 1; r--) {
                Row row = sheet.getRow(r);
                if (row != null) sheet.removeRow(row);
            }
            int r = 1;
            for (User u : staff) {
                Row row = sheet.createRow(r);
                for (int c = 0; c < cols; c++) {
                    Cell cell = row.createCell(c);
                    if (styles[c] != null) cell.setCellStyle(styles[c]);
                }
                row.getCell(0).setCellValue(r);
                row.getCell(1).setCellValue(Objects.toString(u.getPersonalId(), ""));
                row.getCell(2).setCellValue(Objects.toString(u.getFullName(), ""));
                row.getCell(3).setCellValue(Objects.toString(u.getDepartment().getDepartmentName(), ""));
                r++;
            }
            // Ô chọn (dropdown) + gợi ý hiện khi bấm vào ô: người điền biết ngay giá trị hệ thống hiểu.
            // Áp cho cả dòng trống phía dưới để thêm người vẫn có ô chọn.
            int lastRow = Math.max(staff.size(), 500);
            DataValidationHelper v = sheet.getDataValidationHelper();
            java.util.function.BiConsumer<int[], String[]> dropdown = (range, opts) -> {
                String[] values = java.util.Arrays.copyOfRange(opts, 2, opts.length);
                var dv = v.createValidation(v.createExplicitListConstraint(values),
                        new org.apache.poi.ss.util.CellRangeAddressList(1, lastRow, range[0], range[1]));
                dv.setShowPromptBox(true);
                dv.createPromptBox(opts[0], opts[1]);
                dv.setShowErrorBox(true);
                dv.setErrorStyle(DataValidation.ErrorStyle.STOP);
                dv.createErrorBox("Giá trị không hợp lệ", "Chọn một giá trị trong danh sách: " + String.join(", ", values));
                sheet.addValidationData(dv);
            };
            dropdown.accept(new int[]{4, 15}, new String[]{"Xếp loại tháng", "Chọn A, B, C hoặc D.", "A", "B", "C", "D"});
            if (cols > 16) dropdown.accept(new int[]{16, 16}, new String[]{"Kỷ luật",
                    "Chỉ chọn khi người này bị kỷ luật trong đợt; không bị kỷ luật thì để trống cả 3 cột kỷ luật.",
                    "Khiển trách", "Cảnh cáo", "Cách chức", "Buộc thôi việc"});
            if (cols > 17) dropdown.accept(new int[]{17, 17}, new String[]{"Tháng kỷ luật",
                    "Tháng quyết định kỷ luật có hiệu lực (1–12); tháng đó phải có điểm trong dòng.",
                    "8", "9", "10", "11", "12", "1", "2", "3", "4", "5", "6", "7"});
            wb.write(out);
            return out.toByteArray();
        } catch (java.io.IOException e) {
            throw new AppException(ErrorCode.INTERNAL_SERVER_ERROR, "Không tạo được file mẫu: " + e.getMessage());
        }
    }

    private void requireSchool() {
        if (!currentScope().school()) {
            throw new AppException(ErrorCode.UNAUTHORIZED, "Chỉ Phòng TC-HC được duyệt và ban hành điểm tháng.");
        }
    }

    private static boolean hasAny(Authentication auth, Set<String> roles) {
        if (auth == null) return false;
        for (GrantedAuthority a : auth.getAuthorities()) if (roles.contains(a.getAuthority())) return true;
        return false;
    }

    private static String departmentOf(User u) {
        return u.getDepartment() != null ? u.getDepartment().getId() : null;
    }

    // =====================================================================
    // ĐỌC EXCEL (2 định dạng: mỗi dòng 1 tháng, hoặc ma trận 12 cột tháng)
    // =====================================================================

    private record ParsedRating(int rowNumber, User user, int month, int year, MonthlyRatingGrade grade, String note,
                                fit.iuh.evaluation.engine.enums.DisciplineSeverity discipline, String disciplineDecision) {
        ParsedRating(int rowNumber, User user, int month, int year, MonthlyRatingGrade grade, String note) {
            this(rowNumber, user, month, year, grade, note, null, null);
        }
    }

    /** fileUsers: mọi cán bộ có dòng hợp lệ trong tệp, kể cả dòng để trống hết các tháng. */
    private record ParseOutcome(List<ParsedRating> ratings, MonthlyRatingImportResultDto result, Set<String> fileUsers) {
    }

    private ParseOutcome parse(InputStream inputStream, EvaluationPeriod period) {
        int startYear = 2024;
        int endYear = 2025;
        if (period.getAcademicYear() != null && period.getAcademicYear().contains("-")) {
            String[] parts = period.getAcademicYear().split("-");
            try {
                startYear = Integer.parseInt(parts[0].trim());
                endYear = Integer.parseInt(parts[1].trim());
            } catch (Exception ignored) {
            }
        }

        MonthlyRatingImportResultDto result = MonthlyRatingImportResultDto.builder().errors(new ArrayList<>()).build();
        List<ParsedRating> ratings = new ArrayList<>();
        Set<String> fileUsers = new LinkedHashSet<>();

        try (Workbook workbook = WorkbookFactory.create(inputStream)) {
            Sheet sheet = workbook.getSheetAt(0);
            int lastRowNum = sheet.getLastRowNum();

            // 1. Quét tìm dòng tiêu đề (header row)
            int headerRowIndex = -1;
            int colPersonalId = -1;
            int colMonth = -1;
            int colRating = -1;
            int colName = -1;
            int colDiscipline = -1, colDisciplineMonth = -1, colDisciplineDecision = -1; // PHASE-16: kỷ luật
            Map<String, MonthlyRatingGrade> seen = new HashMap<>(); // userId_tháng → điểm (phát hiện trùng khác điểm)
            Map<Integer, Integer> monthColMap = new HashMap<>(); // colIndex -> month (1..12)

            for (int r = 0; r <= Math.min(15, lastRowNum); r++) {
                Row row = sheet.getRow(r);
                if (row == null) continue;
                for (int c = 0; c < row.getLastCellNum(); c++) {
                    String cellVal = getCellStringValue(row.getCell(c)).toLowerCase().trim();
                    if (cellVal.contains("mã nhân sự") || cellVal.contains("mã cán bộ") || cellVal.contains("mã số") || cellVal.equals("personal_id")) {
                        headerRowIndex = r;
                        colPersonalId = c;
                    }
                    if (cellVal.equals("tháng") || cellVal.equals("month")) {
                        colMonth = c;
                    }
                    if (cellVal.contains("xếp loại") || cellVal.contains("loại") || cellVal.equals("rating") || cellVal.equals("grade")) {
                        colRating = c;
                    }
                    if (cellVal.contains("họ và tên") || cellVal.contains("họ tên") || cellVal.equals("full_name")) {
                        colName = c;
                    }
                    if (cellVal.contains("kỷ luật")) {
                        if (cellVal.contains("tháng")) colDisciplineMonth = c;
                        else if (cellVal.contains("số") || cellVal.contains("qđ")) colDisciplineDecision = c;
                        else colDiscipline = c;
                        continue; // không coi là cột tháng / xếp loại
                    }
                    Integer detectedMonth = parseMonthHeader(cellVal);
                    if (detectedMonth != null) {
                        monthColMap.put(c, detectedMonth);
                    }
                }
                if (colPersonalId != -1) {
                    break;
                }
            }

            if (headerRowIndex == -1 || colPersonalId == -1) {
                throw new AppException(ErrorCode.INVALID_REQUEST, "File Excel không hợp lệ: Không tìm thấy cột 'Mã nhân sự' hoặc 'Mã cán bộ'");
            }

            boolean isMatrixMode = !monthColMap.isEmpty();

            Map<String, User> userCache = new HashMap<>();
            userRepository.findAll().forEach(u -> {
                if (u.getPersonalId() != null && !u.getPersonalId().isBlank()) {
                    userCache.put(u.getPersonalId().trim().toUpperCase(), u);
                }
            });

            int totalRows = 0;
            int successCount = 0;

            for (int r = headerRowIndex + 1; r <= lastRowNum; r++) {
                Row row = sheet.getRow(r);
                if (row == null) continue;

                String rawPersonalId = getCellStringValue(row.getCell(colPersonalId)).trim();
                if (rawPersonalId.isEmpty() || rawPersonalId.toLowerCase().contains("tổng cộng") || rawPersonalId.startsWith("…")) {
                    continue;
                }

                totalRows++;
                final int currentRowNum = r + 1;

                User user = userCache.get(rawPersonalId.toUpperCase());
                if (user == null) {
                    addError(result, currentRowNum, rawPersonalId, "Mã cán bộ/nhân sự [" + rawPersonalId + "] không tồn tại trong hệ thống IUH");
                    continue;
                }
                if (!user.isUnitMember() || user.getDepartment() == null) {
                    addError(result, currentRowNum, rawPersonalId, "Cán bộ [" + rawPersonalId + "] không thuộc diện đánh giá (tài khoản hệ thống, đã khoá hoặc chưa có đơn vị)");
                    continue;
                }
                if (colName != -1) {
                    String fileName = getCellStringValue(row.getCell(colName));
                    if (!sameName(fileName, user.getFullName())) {
                        addError(result, currentRowNum, rawPersonalId, "Họ tên \"" + fileName.trim() + "\" không khớp mã [" + rawPersonalId
                                + "] (hệ thống: " + user.getFullName() + ")");
                        continue;
                    }
                }

                fileUsers.add(user.getId());
                if (isMatrixMode) {
                    boolean hasAtLeastOne = false;
                    for (Map.Entry<Integer, Integer> entry : monthColMap.entrySet()) {
                        int m = entry.getValue();
                        String gradeStr = getCellStringValue(row.getCell(entry.getKey())).trim();
                        int y = (m >= 8) ? startYear : endYear;
                        if (gradeStr.isEmpty() || gradeStr.equals("-")) {
                            // chỉ tháng trước ngày tuyển dụng được để trống
                            if (user.getHireDate() == null || !java.time.YearMonth.of(y, m).isBefore(java.time.YearMonth.from(user.getHireDate())))
                                if (!result.getBlankStaff().contains(user.getFullName())) result.getBlankStaff().add(user.getFullName());
                            continue;
                        }
                        MonthlyRatingGrade grade = parseRatingGrade(gradeStr);
                        if (grade == null) {
                            addError(result, currentRowNum, rawPersonalId, "Giá trị xếp loại tháng " + m + " không hợp lệ: " + gradeStr + " (chỉ A, B, C, D)");
                            continue;
                        }
                        if (conflicting(seen, user, m, grade)) {
                            addError(result, currentRowNum, rawPersonalId, "Tháng " + m + " xuất hiện nhiều lần với điểm khác nhau");
                            continue;
                        }
                        ratings.add(new ParsedRating(currentRowNum, user, m, y, grade, null));
                        hasAtLeastOne = true;
                    }
                    if (colDiscipline != -1 || colDisciplineMonth != -1) {
                        String discRaw = colDiscipline == -1 ? "" : getCellStringValue(row.getCell(colDiscipline)).trim();
                        String monthRaw = colDisciplineMonth == -1 ? "" : getCellStringValue(row.getCell(colDisciplineMonth)).trim();
                        String decision = colDisciplineDecision == -1 ? "" : getCellStringValue(row.getCell(colDisciplineDecision)).trim();
                        if (!discRaw.isEmpty() || !monthRaw.isEmpty()) {
                            var level = parseDiscipline(discRaw);
                            Integer dm = parseIntOrNull(monthRaw);
                            if (discRaw.isEmpty()) {
                                addError(result, currentRowNum, rawPersonalId, "Có tháng kỷ luật nhưng thiếu hình thức kỷ luật");
                            } else if (level == null) {
                                addError(result, currentRowNum, rawPersonalId, "Hình thức kỷ luật không hợp lệ: " + discRaw
                                        + " (Khiển trách / Cảnh cáo / Cách chức / Buộc thôi việc)");
                            } else if (dm == null || dm < 1 || dm > 12) {
                                addError(result, currentRowNum, rawPersonalId, "Thiếu hoặc sai tháng kỷ luật (1–12)");
                            } else {
                                // gắn kỷ luật vào ô điểm của đúng tháng trong dòng này
                                int idx = -1;
                                for (int k = ratings.size() - 1; k >= 0; k--) {
                                    ParsedRating pr = ratings.get(k);
                                    if (pr.rowNumber() != currentRowNum) break;
                                    if (pr.month() == dm) { idx = k; break; }
                                }
                                if (idx == -1) {
                                    addError(result, currentRowNum, rawPersonalId, "Tháng kỷ luật " + dm + " không có điểm tháng");
                                } else {
                                    ParsedRating pr = ratings.get(idx);
                                    ratings.set(idx, new ParsedRating(pr.rowNumber(), pr.user(), pr.month(), pr.year(), pr.grade(), pr.note(),
                                            level, decision.isEmpty() ? null : decision));
                                }
                            }
                        }
                    }
                    if (hasAtLeastOne) {
                        successCount++;
                    }
                } else {
                    if (colMonth == -1 || colRating == -1) {
                        addError(result, currentRowNum, rawPersonalId, "Thiếu cột 'Tháng' hoặc 'Xếp loại' trong biểu mẫu");
                        continue;
                    }

                    String monthStr = getCellStringValue(row.getCell(colMonth)).trim();
                    String gradeStr = getCellStringValue(row.getCell(colRating)).trim();

                    int month;
                    try {
                        month = (int) Double.parseDouble(monthStr);
                    } catch (NumberFormatException e) {
                        addError(result, currentRowNum, rawPersonalId, "Tháng không hợp lệ: " + monthStr);
                        continue;
                    }
                    if (month < 1 || month > 12) {
                        addError(result, currentRowNum, rawPersonalId, "Tháng phải từ 1 đến 12");
                        continue;
                    }
                    MonthlyRatingGrade grade = parseRatingGrade(gradeStr);
                    if (grade == null) {
                        addError(result, currentRowNum, rawPersonalId, "Xếp loại không hợp lệ: " + gradeStr + " (chỉ A, B, C, D)");
                        continue;
                    }
                    if (conflicting(seen, user, month, grade)) {
                        addError(result, currentRowNum, rawPersonalId, "Tháng " + month + " xuất hiện nhiều lần với điểm khác nhau");
                        continue;
                    }
                    ratings.add(new ParsedRating(currentRowNum, user, month, (month >= 8) ? startYear : endYear, grade, null));
                    successCount++;
                }
            }

            result.setTotalRows(totalRows);
            result.setSuccessCount(successCount);
            result.setErrorCount(result.getErrors().size());
            // họ tên cho bảng lỗi (người nạp nhìn tên thay vì mã)
            for (var err : result.getErrors()) {
                User u = err.getPersonalId() == null ? null : userCache.get(err.getPersonalId().trim().toUpperCase());
                if (u != null) err.setFullName(u.getFullName());
            }
            return new ParseOutcome(ratings, result, fileUsers);
        } catch (AppException ae) {
            throw ae;
        } catch (Exception e) {
            log.error("Lỗi khi parse file Excel: {}", e.getMessage(), e);
            throw new AppException(ErrorCode.INTERNAL_SERVER_ERROR, "Không thể phân tích dữ liệu Excel: " + e.getMessage());
        }
    }

    private static boolean conflicting(Map<String, MonthlyRatingGrade> seen, User user, int month, MonthlyRatingGrade grade) {
        MonthlyRatingGrade prev = seen.putIfAbsent(user.getId() + "_" + month, grade);
        return prev != null && prev != grade;
    }

    /** So họ tên bỏ học hàm / học vị, phần trong ngoặc, khoảng trắng thừa, không phân biệt hoa thường. */
    static boolean sameName(String a, String b) {
        return normalizeName(a).equals(normalizeName(b));
    }

    static String normalizeName(String raw) {
        if (raw == null) return "";
        String s = raw.replaceAll("\\(.*?\\)", " ").toLowerCase(java.util.Locale.ROOT).trim();
        s = s.replaceAll("^((gs|pgs|ts|ths|cn|ks|bs|ds|đ/c)(\\.\\s*|\\s+))+", "");
        return s.replaceAll("[.\\s]+", " ").trim();
    }

    private static void addError(MonthlyRatingImportResultDto result, int row, String personalId, String reason) {
        result.getErrors().add(MonthlyRatingImportResultDto.RowErrorDto.builder()
                .rowNumber(row).personalId(personalId).reason(reason).build());
    }

    private MonthlyRatingGrade parseRatingGrade(String raw) {
        if (raw == null) return null;
        String normalized = raw.trim().toUpperCase();
        return switch (normalized) {
            case "A", "LOẠI A", "XUẤT SẮC" -> MonthlyRatingGrade.A;
            case "B", "LOẠI B", "TỐT" -> MonthlyRatingGrade.B;
            case "C", "LOẠI C", "HOÀN THÀNH" -> MonthlyRatingGrade.C;
            case "D", "LOẠI D", "KHÔNG HOÀN THÀNH" -> MonthlyRatingGrade.D;
            default -> null; // thai sản, ốm…: thư ký tự chấm A–D (PHASE-11 Q3)
        };
    }

    /** Khiển trách / Cảnh cáo / Cách chức (Giáng chức) / Buộc thôi việc (Khai trừ) — không phân biệt hoa thường. */
    static fit.iuh.evaluation.engine.enums.DisciplineSeverity parseDiscipline(String raw) {
        if (raw == null) return null;
        String v = raw.toLowerCase(java.util.Locale.ROOT).trim();
        if (v.contains("khiển trách")) return fit.iuh.evaluation.engine.enums.DisciplineSeverity.REPRIMAND;
        if (v.contains("cảnh cáo")) return fit.iuh.evaluation.engine.enums.DisciplineSeverity.WARNING;
        if (v.contains("cách chức") || v.contains("giáng chức")) return fit.iuh.evaluation.engine.enums.DisciplineSeverity.DEMOTION;
        if (v.contains("buộc thôi việc") || v.contains("khai trừ")) return fit.iuh.evaluation.engine.enums.DisciplineSeverity.DISMISSAL;
        return null;
    }

    private static Integer parseIntOrNull(String raw) {
        try {
            return raw == null || raw.isBlank() ? null : (int) Double.parseDouble(raw.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private Integer parseMonthHeader(String text) {
        if (text == null) return null;
        String val = text.toLowerCase().trim();
        Pattern pattern = Pattern.compile("(?:tháng|t|m)\\s*([0-9]{1,2})");
        Matcher matcher = pattern.matcher(val);
        if (matcher.find()) {
            try {
                int m = Integer.parseInt(matcher.group(1));
                if (m >= 1 && m <= 12) return m;
            } catch (NumberFormatException ignored) {
            }
        }
        return null;
    }

    private String getCellStringValue(Cell cell) {
        if (cell == null) return "";
        return switch (cell.getCellType()) {
            case STRING -> cell.getStringCellValue();
            case NUMERIC -> {
                if (DateUtil.isCellDateFormatted(cell)) {
                    yield cell.getDateCellValue().toString();
                }
                double d = cell.getNumericCellValue();
                if (d == (long) d) {
                    yield String.valueOf((long) d);
                } else {
                    yield String.valueOf(d);
                }
            }
            case BOOLEAN -> String.valueOf(cell.getBooleanCellValue());
            case FORMULA -> {
                try {
                    yield cell.getStringCellValue();
                } catch (Exception e) {
                    try {
                        yield String.valueOf((long) cell.getNumericCellValue());
                    } catch (Exception ex) {
                        yield "";
                    }
                }
            }
            default -> "";
        };
    }
}
