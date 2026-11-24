package fit.iuh.notification;

import fit.iuh.evaluation.entity.EvaluationPeriod;
import fit.iuh.evaluation.entity.PersonalEvaluation;
import fit.iuh.evaluation.entity.enums.PeriodStatus;
import fit.iuh.evaluation.entity.enums.PersonalEvaluationStatus;
import fit.iuh.evaluation.policy.DossierWindowPolicy;
import fit.iuh.evaluation.policy.EvaluationAccessPolicy;
import fit.iuh.evaluation.repository.EvaluationPeriodRepository;
import fit.iuh.evaluation.repository.PartyCellRepository;
import fit.iuh.evaluation.repository.PersonalEvaluationRepository;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.repository.user.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Nhắc hạn nộp hồ sơ tự đánh giá cá nhân (TC-08). Chạy 8:00 sáng mỗi ngày giờ Việt Nam.
 * <p>
 * Mốc nhắc cấu hình được ({@code ees.notification.reminder-days}, mặc định 3 và 1 ngày trước hạn).
 * Điều kiện là "còn ≤ N ngày" (không phải "đúng N ngày") nên nếu máy chủ tắt đúng hôm đó thì hôm sau vẫn nhắc bù;
 * mỗi mốc chỉ gửi một lần nhờ dedupKey (an toàn cả khi chạy nhiều máy chủ).
 * Hạn nộp lấy từ {@code EvaluationPeriod.personalDeadline} (mốc nội bộ, CV 882 không quy định).
 */
@Slf4j
@Component
public class NotificationScheduler {

    static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final EvaluationPeriodRepository periods;
    private final PersonalEvaluationRepository evaluations;
    private final UserRepository users;
    private final NotificationService notifications;
    private final List<Integer> reminderDays;
    /** Chi bộ (bí thư phụ trách); null trong test cũ → chỉ dùng vai trò BI_THU_CHI_BO. */
    private final PartyCellRepository partyCells;

    public NotificationScheduler(EvaluationPeriodRepository periods, PersonalEvaluationRepository evaluations,
                                 UserRepository users, NotificationService notifications, List<Integer> reminderDays) {
        this(periods, evaluations, users, notifications, null, reminderDays);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public NotificationScheduler(EvaluationPeriodRepository periods, PersonalEvaluationRepository evaluations,
                                 UserRepository users, NotificationService notifications, PartyCellRepository partyCells,
                                 @Value("${ees.notification.reminder-days:3,1}") List<Integer> reminderDays) {
        this.periods = periods;
        this.evaluations = evaluations;
        this.users = users;
        this.notifications = notifications;
        this.partyCells = partyCells;
        this.reminderDays = reminderDays.stream().filter(d -> d >= 0).sorted().toList();
    }

    @Scheduled(cron = "${ees.notification.reminder-cron:0 0 8 * * *}", zone = "Asia/Ho_Chi_Minh")
    public void scheduledRun() {
        try {
            int sent = remindPersonalDeadlines(LocalDate.now(VN));
            log.info("Nhắc hạn nộp hồ sơ: đã gửi {} thông báo.", sent);
            int review = remindReviewDeadlines(LocalDate.now(VN));
            log.info("Nhắc hạn duyệt hồ sơ (chi bộ, trưởng đơn vị): đã gửi {} thông báo.", review);
            int digest = digestNewSubmissions(LocalDate.now(VN));
            log.info("Tổng hợp hồ sơ mới nộp: đã gửi {} thông báo.", digest);
            log.info("Nhắc họp bình xét trước hạn nộp đơn vị: {}.", remindUnitMeetings(LocalDate.now(VN)));
            log.info("Báo bắt đầu giai đoạn: {}; nhắc lô điểm nháp: {}; nhắc TC-HC duyệt lô: {}.",
                    notifyStageStarted(new java.util.Date()), remindRatingDrafts(LocalDate.now(VN)), remindPendingBatches(LocalDate.now(VN)));
        } catch (Exception e) {
            log.error("Nhắc hạn nộp hồ sơ thất bại: {}", e.getMessage(), e);
        }
    }

    /** Gửi nhắc hạn cho mọi đợt đang mở; trả về số thông báo đã tạo. */
    public int remindPersonalDeadlines(LocalDate today) {
        int total = 0;
        for (EvaluationPeriod period : periods.findByStatus(PeriodStatus.OPEN)) {
            if (period.getPersonalDeadline() == null) continue;
            LocalDate deadline = period.getPersonalDeadline().toInstant().atZone(VN).toLocalDate();
            long daysLeft = ChronoUnit.DAYS.between(today, deadline);
            Integer milestone = milestoneFor(daysLeft);
            if (milestone == null) continue;

            // Đã nộp = mọi trạng thái trừ DRAFT và RETURNED; chưa tạo hồ sơ cũng tính là chưa nộp
            Set<String> submitted = evaluations.findByPeriodId(period.getId()).stream()
                    .filter(e -> e.getStatus() != null && e.getStatus() != PersonalEvaluationStatus.DRAFT
                            && e.getStatus() != PersonalEvaluationStatus.RETURNED)
                    .map(PersonalEvaluation::getUserId).collect(Collectors.toSet());

            String when = daysLeft == 0 ? "hôm nay" : "còn " + daysLeft + " ngày";
            String title = "Nhắc hạn nộp hồ sơ tự đánh giá — " + when;
            String content = "Hạn nộp hồ sơ tự đánh giá " + period.getName() + " là " + DATE.format(deadline)
                    + ". Bạn chưa nộp hồ sơ, vui lòng hoàn thành trước hạn.";
            List<NotificationService.Message> messages = users.findEvaluatedStaffIds().stream()
                    .filter(userId -> !submitted.contains(userId))
                    .map(userId -> new NotificationService.Message(userId, title, content,
                            Notification.Type.REMINDER_DEADLINE, NotificationEventListener.DOSSIER_LINK,
                            "REMIND:" + period.getId() + ":" + userId + ":D" + milestone))
                    .toList();
            total += notifications.send(messages);
        }
        return total;
    }

    static final String UNIT_REVIEW_LINK = "/unit/staff-evaluations";
    static final String PARTY_REVIEW_LINK = "/party/evaluation-reviews";

    /**
     * Nhắc người duyệt trước hạn duyệt hồ sơ (chốt danh sách bình xét): hồ sơ chưa duyệt khi chốt sẽ không vào danh sách,
     * nên nhắc bí thư chi bộ (hồ sơ quản lý là Đảng viên chờ nhận xét) và trưởng đơn vị (hồ sơ chờ duyệt).
     * Trưởng đơn vị = departments.head_user_id; đơn vị chưa gán thì nhắc người có vai trò trưởng khoa / trưởng đơn vị.
     */
    public int remindReviewDeadlines(LocalDate today) {
        int total = 0;
        for (EvaluationPeriod period : periods.findByStatus(PeriodStatus.OPEN)) {
            java.util.Date reviewDeadline = DossierWindowPolicy.reviewDeadline(period);
            if (reviewDeadline == null) continue;
            LocalDate deadline = reviewDeadline.toInstant().atZone(VN).toLocalDate();
            long daysLeft = ChronoUnit.DAYS.between(today, deadline);
            Integer milestone = milestoneFor(daysLeft);
            if (milestone == null) continue;
            String when = daysLeft == 0 ? "hôm nay" : "còn " + daysLeft + " ngày";

            List<PersonalEvaluation> awaiting = evaluations.findByPeriodId(period.getId()).stream()
                    .filter(e -> e.getStatus() != null && e.getStatus().isAwaitingApproval()).toList();
            if (awaiting.isEmpty()) continue;
            Map<String, User> owners = users.findAllById(awaiting.stream().map(PersonalEvaluation::getUserId).distinct().toList())
                    .stream().collect(Collectors.toMap(User::getId, u -> u, (a, b) -> a));
            List<NotificationService.Message> messages = new ArrayList<>();

            // 1. Chi bộ: quản lý là Đảng viên đã nộp, chưa có nhận xét
            Map<String, Long> partyPending = awaiting.stream()
                    .filter(e -> e.getStatus() == PersonalEvaluationStatus.SUBMITTED && EvaluationAccessPolicy.needsPartyReview(e)
                            && e.getPartyCellId() != null)
                    .collect(Collectors.groupingBy(PersonalEvaluation::getPartyCellId, Collectors.counting()));
            partyPending.forEach((cellId, count) -> partyReviewers(cellId).forEach(userId -> messages.add(new NotificationService.Message(
                    userId, "Nhắc hạn nhận xét chi bộ — " + when,
                    "Còn " + count + " hồ sơ viên chức quản lý là Đảng viên chờ chi bộ nhận xét (Mẫu 03). Hạn duyệt hồ sơ "
                            + period.getName() + " là " + DATE.format(deadline) + "; hồ sơ chưa xong sẽ không vào danh sách bình xét.",
                    Notification.Type.REMINDER_REVIEW_DEADLINE, PARTY_REVIEW_LINK,
                    "REMIND_REVIEW:" + period.getId() + ":PARTY:" + cellId + ":" + userId + ":D" + milestone))));

            // 2. Trưởng đơn vị: hồ sơ chờ duyệt theo đơn vị của cán bộ
            Map<String, Long> unitPending = awaiting.stream()
                    .map(e -> owners.get(e.getUserId()))
                    .filter(u -> u != null && u.getDepartment() != null)
                    .collect(Collectors.groupingBy(u -> u.getDepartment().getId(), Collectors.counting()));
            unitPending.forEach((deptId, count) -> unitApprovers(deptId).forEach(userId -> messages.add(new NotificationService.Message(
                    userId, "Nhắc hạn duyệt hồ sơ tự đánh giá — " + when,
                    "Đơn vị còn " + count + " hồ sơ chưa duyệt. Hạn duyệt hồ sơ " + period.getName() + " là " + DATE.format(deadline)
                            + "; hồ sơ chưa duyệt khi chốt danh sách sẽ không vào danh sách bình xét.",
                    Notification.Type.REMINDER_REVIEW_DEADLINE, UNIT_REVIEW_LINK,
                    "REMIND_REVIEW:" + period.getId() + ":UNIT:" + deptId + ":" + userId + ":D" + milestone))));

            total += notifications.send(messages);
        }
        return total;
    }

    /**
     * Tổng hợp hằng ngày cho người duyệt: số hồ sơ nộp lần đầu trong 24 giờ qua đang chờ xử lý (thay cho báo từng hồ sơ,
     * tránh dồn hàng trăm thông báo; hồ sơ nộp lại sau khi bị trả về được báo ngay lúc nộp).
     */
    public int digestNewSubmissions(LocalDate today) {
        java.util.Date since = java.util.Date.from(today.atTime(8, 0).minusDays(1).atZone(VN).toInstant());
        int total = 0;
        for (EvaluationPeriod period : periods.findByStatus(PeriodStatus.OPEN)) {
            List<PersonalEvaluation> fresh = evaluations.findByPeriodId(period.getId()).stream()
                    .filter(e -> e.getStatus() != null && e.getStatus().isAwaitingApproval()
                            && e.getSubmittedAt() != null && !e.getSubmittedAt().before(since))
                    .toList();
            if (fresh.isEmpty()) continue;
            Map<String, User> owners = users.findAllById(fresh.stream().map(PersonalEvaluation::getUserId).distinct().toList())
                    .stream().collect(Collectors.toMap(User::getId, u -> u, (a, b) -> a));
            List<NotificationService.Message> messages = new ArrayList<>();
            String day = DATE.format(today);
            fresh.stream()
                    .filter(e -> e.getStatus() == PersonalEvaluationStatus.SUBMITTED && EvaluationAccessPolicy.needsPartyReview(e)
                            && e.getPartyCellId() != null)
                    .collect(Collectors.groupingBy(PersonalEvaluation::getPartyCellId, Collectors.counting()))
                    .forEach((cellId, count) -> partyReviewers(cellId).forEach(userId -> messages.add(new NotificationService.Message(
                            userId, "Có " + count + " hồ sơ mới chờ chi bộ nhận xét",
                            count + " viên chức quản lý là Đảng viên đã nộp hồ sơ trong 24 giờ qua (" + period.getName() + ").",
                            Notification.Type.DOSSIER_PENDING_REVIEW, PARTY_REVIEW_LINK,
                            "DIGEST:" + period.getId() + ":PARTY:" + cellId + ":" + userId + ":" + day))));
            fresh.stream().map(e -> owners.get(e.getUserId()))
                    .filter(u -> u != null && u.getDepartment() != null)
                    .collect(Collectors.groupingBy(u -> u.getDepartment().getId(), Collectors.counting()))
                    .forEach((deptId, count) -> unitApprovers(deptId).forEach(userId -> messages.add(new NotificationService.Message(
                            userId, "Có " + count + " hồ sơ mới nộp chờ duyệt",
                            count + " hồ sơ tự đánh giá được nộp trong 24 giờ qua (" + period.getName() + ").",
                            Notification.Type.DOSSIER_PENDING_REVIEW, UNIT_REVIEW_LINK,
                            "DIGEST:" + period.getId() + ":UNIT:" + deptId + ":" + userId + ":" + day))));
            total += notifications.send(messages);
        }
        return total;
    }

    /** Họp bình xét; null trong test cũ → bỏ qua nhắc họp. */
    private fit.iuh.evaluation.voting.service.VotingService voting;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setVoting(@org.springframework.context.annotation.Lazy fit.iuh.evaluation.voting.service.VotingService voting) { this.voting = voting; }

    /** Hồ sơ đơn vị; null trong test cũ → nhắc theo tiến độ họp. */
    private fit.iuh.evaluation.repository.EmulationDossierRepository dossiers;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setDossiers(fit.iuh.evaluation.repository.EmulationDossierRepository dossiers) { this.dossiers = dossiers; }

    /** Còn 3 / 1 ngày tới hạn nộp hồ sơ đơn vị mà đơn vị chưa nộp (chưa họp xong hoặc họp xong chưa ký nộp): nhắc trưởng đơn vị và thư ký. */
    public int remindUnitMeetings(LocalDate today) {
        if (voting == null) return 0;
        int total = 0;
        for (EvaluationPeriod period : periods.findByStatus(PeriodStatus.OPEN)) {
            if (period.getUnitDeadline() == null) continue;
            LocalDate deadline = period.getUnitDeadline().toInstant().atZone(VN).toLocalDate();
            long daysLeft = ChronoUnit.DAYS.between(today, deadline);
            Integer milestone = milestoneFor(daysLeft);
            if (milestone == null) continue;
            String when = daysLeft == 0 ? "hôm nay" : "còn " + daysLeft + " ngày";
            Set<String> depts = users.findAllById(users.findEvaluatedStaffIds()).stream().filter(u -> u.getDepartment() != null)
                    .map(u -> u.getDepartment().getId()).collect(Collectors.toSet());
            List<NotificationService.Message> messages = new ArrayList<>();
            for (String deptId : depts) {
                boolean submitted = dossiers != null && dossiers.findByPeriodIdAndDepartmentId(period.getId(), deptId)
                        .map(d -> d.getStatus() != null && d.getStatus() != fit.iuh.evaluation.entity.enums.EmulationDossierStatus.DRAFT
                                && d.getStatus() != fit.iuh.evaluation.entity.enums.EmulationDossierStatus.RETURNED).orElse(false);
                if (submitted) continue;
                boolean met = voting.meetingFinished(period.getId(), deptId);
                Set<String> to = unitApprovers(deptId);
                users.findByRoles_Name("THU_KY").stream().filter(u -> !u.isDisabled() && u.getDepartment() != null
                        && deptId.equals(u.getDepartment().getId())).map(User::getId).forEach(to::add);
                to.forEach(userId -> messages.add(new NotificationService.Message(userId, "Nhắc nộp hồ sơ thi đua đơn vị — " + when,
                        (met ? "Đơn vị đã họp xong nhưng chưa ký duyệt & nộp hồ sơ. " : "Đơn vị chưa họp bình xét xong. ") + "Hạn nộp hồ sơ đơn vị " + period.getName() + " là " + DATE.format(deadline)
                                + "; quá hạn thì đơn vị không nộp được hồ sơ lên cấp Trường.",
                        Notification.Type.STAGE_STARTED, "/unit/quality-evaluation",
                        "REMIND_MEETING:" + period.getId() + ":" + deptId + ":" + userId + ":D" + milestone)));
            }
            total += notifications.send(messages);
        }
        return total;
    }

    /** Lô điểm tháng; null trong test cũ → bỏ qua các nhắc về lô. */
    private fit.iuh.evaluation.repository.MonthlyRatingBatchRepository batches;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setBatches(fit.iuh.evaluation.repository.MonthlyRatingBatchRepository batches) { this.batches = batches; }

    static final String MONTHLY_RATINGS_LINK = "/evaluation/monthly-ratings";

    /**
     * Hết hạn giai đoạn trước → báo người phụ trách giai đoạn đang chạy (một lần, gom vào lượt chạy 8:00 hằng ngày):
     * hết hạn nộp cá nhân → chi bộ + trưởng đơn vị; hết hạn duyệt → thư ký + trưởng đơn vị; hết hạn đơn vị → TC-HC + Hội đồng Trường.
     */
    public int notifyStageStarted(java.util.Date now) {
        int total = 0;
        for (EvaluationPeriod period : periods.findByStatus(PeriodStatus.OPEN)) {
            java.util.Date personal = period.getPersonalDeadline(), review = DossierWindowPolicy.reviewDeadline(period), unit = period.getUnitDeadline();
            String stage, title, content, link;
            Set<String> to;
            if (unit != null && !now.before(unit)) {
                stage = "S4"; link = "/council/appraisal-dashboard";
                title = "Bắt đầu thẩm định cấp Trường — " + period.getName();
                content = "Đã hết hạn nộp hồ sơ đơn vị. Hội đồng Trường thẩm định hồ sơ thi đua các đơn vị.";
                to = roleUsers("ADMIN_TCHC", "TV_HOI_DONG_TRUONG", "CHU_TICH_HD_TRUONG");
            } else if (review != null && !now.before(review)) {
                stage = "S3"; link = "/unit/quality-evaluation";
                title = "Bắt đầu bình xét thi đua đơn vị — " + period.getName();
                content = "Đã chốt danh sách bình xét. Đơn vị tổ chức họp bình xét và nộp hồ sơ thi đua trước hạn "
                        + DossierWindowPolicy.format(unit) + ".";
                to = roleUsers("THU_KY");
                to.addAll(allUnitApprovers());
            } else if (personal != null && !now.before(personal)) {
                stage = "S2"; link = UNIT_REVIEW_LINK;
                title = "Bắt đầu nhận xét, duyệt hồ sơ — " + period.getName();
                content = "Đã hết hạn nộp hồ sơ cá nhân. Chi bộ nhận xét, trưởng đơn vị duyệt hồ sơ trước hạn "
                        + DossierWindowPolicy.format(review) + ".";
                to = allUnitApprovers();
                to.addAll(roleUsers("BI_THU_CHI_BO"));
                if (partyCells != null) partyCells.findAll().stream().map(fit.iuh.evaluation.entity.PartyCell::getSecretaryId)
                        .filter(Objects::nonNull).forEach(to::add);
            } else continue;
            String key = "STAGE:" + period.getId() + ":" + stage + ":";
            total += notifications.send(to.stream().map(userId -> new NotificationService.Message(userId, title, content,
                    Notification.Type.STAGE_STARTED, link, key + userId)).toList());
        }
        return total;
    }

    /** Còn ≤ 2 ngày tới hạn nạp điểm tháng: nhắc người nạp các lô còn nháp (chưa gửi TC-HC). */
    public int remindRatingDrafts(LocalDate today) {
        if (batches == null) return 0;
        int total = 0;
        for (EvaluationPeriod period : activePeriods()) {
            if (period.getRatingDeadline() == null) continue;
            LocalDate deadline = period.getRatingDeadline().toInstant().atZone(VN).toLocalDate();
            long daysLeft = ChronoUnit.DAYS.between(today, deadline);
            if (daysLeft < 0 || daysLeft > 2) continue;
            String when = daysLeft == 0 ? "hôm nay" : "còn " + daysLeft + " ngày";
            total += notifications.send(batches.findByPeriodIdAndStatus(period.getId(), fit.iuh.evaluation.entity.MonthlyRatingBatch.Status.DRAFT)
                    .stream().filter(b -> b.getSubmittedBy() != null)
                    .map(b -> new NotificationService.Message(b.getSubmittedBy(), "Danh sách xếp loại tháng chưa gửi — " + when,
                            "Đơn vị còn danh sách xếp loại đang lưu nháp. Hạn nạp điểm tháng là "
                                    + DossierWindowPolicy.format(period.getRatingDeadline()) + "; quá hạn sẽ không gửi được.",
                            Notification.Type.RATING_IMPORT_REQUESTED, MONTHLY_RATINGS_LINK,
                            "REMIND_DRAFT:" + b.getId() + ":" + today)).toList());
        }
        return total;
    }

    /** Hằng ngày: còn lô điểm tháng chờ duyệt thì nhắc Phòng TC-HC (không chặn gì). */
    public int remindPendingBatches(LocalDate today) {
        if (batches == null) return 0;
        int total = 0;
        for (EvaluationPeriod period : activePeriods()) {
            long pending = batches.findByPeriodIdAndStatus(period.getId(), fit.iuh.evaluation.entity.MonthlyRatingBatch.Status.SUBMITTED).size();
            if (pending == 0) continue;
            total += notifications.send(roleUsers("ADMIN_TCHC").stream().map(userId -> new NotificationService.Message(userId,
                    "Còn " + pending + " danh sách xếp loại tháng chờ duyệt",
                    "Các đơn vị đã gửi danh sách xếp loại tháng (" + period.getName() + "), chờ Phòng TC-HC duyệt và ban hành.",
                    Notification.Type.MONTHLY_RATING_BATCH_SUBMITTED, MONTHLY_RATINGS_LINK,
                    "REMIND_BATCH:" + period.getId() + ":" + userId + ":" + today)).toList());
        }
        return total;
    }

    private List<EvaluationPeriod> activePeriods() {
        List<EvaluationPeriod> out = new ArrayList<>(periods.findByStatus(PeriodStatus.PREPARING));
        out.addAll(periods.findByStatus(PeriodStatus.OPEN));
        return out;
    }

    private Set<String> roleUsers(String... roles) {
        Set<String> ids = new LinkedHashSet<>();
        for (String role : roles) users.findByRoles_Name(role).stream().filter(u -> !u.isDisabled()).map(User::getId).forEach(ids::add);
        return ids;
    }

    /** Trưởng đơn vị của mọi đơn vị (đã gán, hoặc người có vai trò trưởng khoa / trưởng đơn vị). */
    private Set<String> allUnitApprovers() {
        // roles nạp lười, bộ nhắc chạy ngoài giao dịch → lọc vai trò bằng truy vấn, không đọc u.getRoles()
        Set<String> ids = new LinkedHashSet<>();
        users.findAll().stream().filter(u -> !u.isDisabled() && u.getDepartment() != null && u.getId().equals(u.getDepartment().getHeadUserId()))
                .map(User::getId).forEach(ids::add);
        ids.addAll(roleUsers("TRUONG_KHOA", "TRUONG_DON_VI"));
        return ids;
    }

    /** Bí thư phụ trách chi bộ (ees_party_cells.secretary_id) và người có vai trò bí thư sinh hoạt ở chi bộ đó. */
    Set<String> partyReviewers(String cellId) {
        Set<String> ids = new LinkedHashSet<>();
        if (partyCells != null) {
            partyCells.findById(cellId).map(fit.iuh.evaluation.entity.PartyCell::getSecretaryId).filter(Objects::nonNull).ifPresent(ids::add);
        }
        users.findByRoles_Name("BI_THU_CHI_BO").stream()
                .filter(u -> !u.isDisabled() && cellId.equals(u.getPartyCellId()))
                .map(User::getId).forEach(ids::add);
        return ids;
    }

    /** Trưởng đơn vị đã gán; nếu chưa gán thì những người có vai trò trưởng khoa / trưởng đơn vị trong đơn vị. */
    Set<String> unitApprovers(String deptId) {
        List<User> staff = users.findByDepartment_Id(deptId);
        Set<String> ids = new LinkedHashSet<>();
        staff.stream().filter(u -> u.getDepartment() != null && u.getId().equals(u.getDepartment().getHeadUserId()) && !u.isDisabled())
                .map(User::getId).forEach(ids::add);
        if (ids.isEmpty()) {
            for (String role : List.of("TRUONG_KHOA", "TRUONG_DON_VI"))
                users.findByRoles_Name(role).stream().filter(u -> !u.isDisabled() && u.getDepartment() != null && deptId.equals(u.getDepartment().getId()))
                        .map(User::getId).forEach(ids::add);
        }
        return ids;
    }

    /** Mốc nhắc gần nhất đã tới: mốc nhỏ nhất N mà daysLeft ≤ N; null nếu đã quá hạn hoặc chưa tới mốc nào. */
    Integer milestoneFor(long daysLeft) {
        if (daysLeft < 0) return null;
        for (Integer d : reminderDays) if (daysLeft <= d) return d;
        return null;
    }
}
