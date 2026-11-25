package fit.iuh.evaluation.history;

import fit.iuh.evaluation.history.AchievementRecord.Kind;
import fit.iuh.evaluation.history.AchievementRecord.Source;
import fit.iuh.evaluation.history.AchievementRecord.Status;
import fit.iuh.evaluation.history.AchievementRecord.SubjectType;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.repository.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Lịch sử thi đua hợp nhất của cá nhân và đơn vị (PHASE-09, Giai đoạn 1b).
 * <ul>
 *   <li>Cán bộ tự nhập lịch sử của mình — lưu ngay (PENDING) và dùng điền sẵn Mẫu 06.</li>
 *   <li>Phòng TC-HC (giữ quyết định gốc) xác thực mọi lịch sử cá nhân — kể cả của trưởng đơn vị (quyết định 2026-11-21);
 *       lãnh đạo đơn vị chỉ xem lịch sử cán bộ trong đơn vị.</li>
 *   <li>Đơn vị nhập lịch sử tập thể; Phòng TC-HC xác thực.</li>
 * </ul>
 * Dòng VERIFIED vẫn sửa được nhưng sẽ quay về PENDING; dòng nguồn SYSTEM không ai sửa/xóa được.
 */
@Service
@RequiredArgsConstructor
public class AchievementHistoryService {
    private static final Pattern YEAR = Pattern.compile("^(\\d{4})-(\\d{4})$");

    static final Set<String> ADMIN_ROLES = Set.of("ROLE_ADMIN", "ROLE_QUAN_TRI_VIEN_HE_THONG", "ROLE_ADMIN_TCHC");
    /** Lãnh đạo đơn vị: duyệt lịch sử cá nhân của cán bộ trong đơn vị. */
    static final Set<String> UNIT_LEADER_ROLES = Set.of("ROLE_TRUONG_KHOA", "ROLE_TRUONG_DON_VI");
    /** Được nhập lịch sử tập thể của đơn vị mình. */
    static final Set<String> UNIT_EDITOR_ROLES = Set.of("ROLE_TRUONG_KHOA", "ROLE_TRUONG_DON_VI", "ROLE_THU_KY", "ROLE_QUAN_TRI_VIEN_KHOA");

    private final AchievementRecordRepository records;
    private final UserRepository users;
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.context.ApplicationEventPublisher eventPublisher;

    /** Một dòng lịch sử trả về / nhận vào qua API. Các trường source, status, review* chỉ đọc. */
    public record Item(String id, Kind kind, String academicYear, AchievementCode code, String content,
                       String decisionNumber, LocalDate decisionDate, String issuingAuthority,
                       SubjectType subjectType, String userId, String ownerName, String departmentId,
                       Source source, Status status, String reviewNote, String reviewedBy, Instant reviewedAt) {

        /** Tương thích client cũ (chỉ gửi kind, năm, nội dung, số quyết định). */
        public Item(String id, Kind kind, String academicYear, String content, String decisionNumber) {
            this(id, kind, academicYear, null, content, decisionNumber, null, null,
                    null, null, null, null, null, null, null, null, null);
        }

        static Item of(AchievementRecord r, String ownerName) {
            return new Item(r.getId(), r.getKind(), r.getAcademicYear(), r.getCode(), r.getContent(),
                    r.getDecisionNumber(), r.getDecisionDate(), r.getIssuingAuthority(),
                    r.getSubjectType(), r.getUserId(), ownerName, r.getDepartmentId(),
                    r.getSource(), r.getStatus(), r.getReviewNote(), r.getReviewedBy(), r.getReviewedAt());
        }

        static Item of(AchievementRecord r) {
            return of(r, null);
        }
    }

    // =====================================================================
    // CÁ NHÂN TỰ NHẬP (/my-history)
    // =====================================================================

    @Transactional(readOnly = true)
    public List<Item> mine() {
        return records.findByUserIdOrderByAcademicYearDescCreatedAtAsc(me().getId()).stream()
                .filter(r -> r.getSubjectType() == SubjectType.PERSON)
                .map(Item::of).toList();
    }

    @Transactional
    public Item create(Item input) {
        User me = me();
        AchievementRecord r = AchievementRecord.builder()
                .subjectType(SubjectType.PERSON).userId(me.getId())
                .source(Source.SELF_DECLARED).status(Status.PENDING).createdBy(me.getPersonalId()).build();
        apply(r, input);
        oneTitlePerYear(r);
        return Item.of(records.save(stamp(r, true)));
    }

    @Transactional
    public Item update(String id, Item input) {
        AchievementRecord r = ownPersonal(id);
        apply(r, input);
        oneTitlePerYear(r);
        resetReview(r);
        return Item.of(records.save(stamp(r, false)));
    }

    @Transactional
    public void delete(String id) {
        AchievementRecord r = ownPersonal(id);
        if (r.getStatus() == Status.VERIFIED)
            throw new AppException(ErrorCode.INVALID_REQUEST, "Dòng đã được đơn vị xác thực, không thể xóa.");
        records.delete(r);
    }

    /** Nhập Excel: thêm mọi dòng hợp lệ chưa có (cùng loại, năm, nội dung); báo lỗi kèm số dòng. */
    @Transactional
    public List<Item> importRows(List<Item> rows) {
        if (rows == null || rows.isEmpty()) throw new AppException(ErrorCode.INVALID_REQUEST, "Tệp không có dòng dữ liệu nào.");
        if (rows.size() > 500) throw new AppException(ErrorCode.INVALID_REQUEST, "Mỗi lần nhập tối đa 500 dòng.");
        User me = me();
        Set<String> existing = new HashSet<>();
        for (var r : records.findByUserIdOrderByAcademicYearDescCreatedAtAsc(me.getId()))
            existing.add(key(r.getKind(), r.getAcademicYear(), r.getContent()));
        List<AchievementRecord> toSave = new ArrayList<>();
        for (int i = 0; i < rows.size(); i++) {
            AchievementRecord r = AchievementRecord.builder()
                    .subjectType(SubjectType.PERSON).userId(me.getId())
                    .source(Source.SELF_DECLARED).status(Status.PENDING).createdBy(me.getPersonalId()).build();
            try {
                apply(r, rows.get(i));
            } catch (AppException e) {
                throw new AppException(ErrorCode.INVALID_REQUEST, "Dòng " + (i + 2) + ": " + e.getMessage());
            }
            if (!existing.add(key(r.getKind(), r.getAcademicYear(), r.getContent()))) continue;
            try {
                oneTitlePerYear(r, toSave);
            } catch (AppException e) {
                throw new AppException(ErrorCode.INVALID_REQUEST, "Dòng " + (i + 2) + ": " + e.getMessage());
            }
            toSave.add(stamp(r, true));
        }
        records.saveAll(toSave);
        return mine();
    }

    // =====================================================================
    // ĐƠN VỊ DUYỆT LỊCH SỬ CÁ NHÂN
    // =====================================================================

    /**
     * Danh sách dòng lịch sử cá nhân theo trạng thái trong một đơn vị.
     * Lãnh đạo đơn vị chỉ xem được đơn vị mình; quản trị / TC-HC xem đơn vị bất kỳ (departmentId bắt buộc).
     */
    @Transactional(readOnly = true)
    public List<Item> personalForReview(String departmentId, Status status) {
        User me = me();
        Status wanted = status != null ? status : Status.PENDING;
        if (isAdmin() && (departmentId == null || departmentId.isBlank())) {
            // TC-HC: hàng chờ xác thực của toàn trường
            List<AchievementRecord> rows = records.findBySubjectTypeAndStatusOrderByAcademicYearDesc(SubjectType.PERSON, wanted);
            Map<String, User> owners = users.findAllById(rows.stream().map(AchievementRecord::getUserId).distinct().toList()).stream()
                    .collect(Collectors.toMap(User::getId, Function.identity(), (a, b) -> a));
            return rows.stream().map(r -> Item.of(r, owners.containsKey(r.getUserId()) ? owners.get(r.getUserId()).getFullName() : null)).toList();
        }
        String deptId = reviewDepartment(me, departmentId);
        Map<String, User> staff = users.findByDepartment_Id(deptId).stream()
                .collect(Collectors.toMap(User::getId, Function.identity(), (a, b) -> a));
        if (staff.isEmpty()) return List.of();
        return records.findBySubjectTypeAndUserIdInAndStatusOrderByAcademicYearDesc(
                        SubjectType.PERSON, staff.keySet(), status != null ? status : Status.PENDING).stream()
                .map(r -> Item.of(r, staff.get(r.getUserId()).getFullName()))
                .toList();
    }

    @Transactional
    public Item verify(String id) {
        return review(id, Status.VERIFIED, null);
    }

    @Transactional
    public Item reject(String id, String note) {
        if (note == null || note.isBlank())
            throw new AppException(ErrorCode.INVALID_REQUEST, "Bắt buộc nhập lý do từ chối.");
        return review(id, Status.REJECTED, note.trim());
    }

    private Item review(String id, Status outcome, String note) {
        User me = me();
        AchievementRecord r = records.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Không tìm thấy dòng lịch sử."));
        if (r.getSource() == Source.SYSTEM)
            throw new AppException(ErrorCode.INVALID_REQUEST, "Dòng do hệ thống ghi nhận, không cần xác thực.");
        if (r.getSubjectType() == SubjectType.PERSON) {
            if (Objects.equals(r.getUserId(), me.getId()))
                throw new AppException(ErrorCode.UNAUTHORIZED, "Không thể tự xác thực lịch sử của chính mình.");
            if (!isAdmin())
                throw new AppException(ErrorCode.UNAUTHORIZED, "Lịch sử thi đua cá nhân do Phòng TC-HC xác thực.");
        } else if (!isAdmin()) {
            // Lịch sử tập thể: đơn vị tự nhập, Phòng TC-HC xác thực
            throw new AppException(ErrorCode.UNAUTHORIZED, "Lịch sử tập thể do Phòng TC-HC xác thực.");
        }
        r.setStatus(outcome);
        r.setReviewNote(note);
        r.setReviewedBy(me.getPersonalId());
        r.setReviewedAt(Instant.now());
        AchievementRecord saved = records.save(stamp(r, false));
        if (outcome == Status.VERIFIED && saved.getSubjectType() == SubjectType.PERSON && saved.getCode() == AchievementCode.CHIEN_SI_THI_DUA_CO_SO)
            records.deleteAll(sameYearTitles(saved, List.of()).stream().filter(x -> x.getCode() == AchievementCode.LAO_DONG_TIEN_TIEN).toList());
        if (eventPublisher != null && saved.getSubjectType() == SubjectType.PERSON && saved.getUserId() != null) {
            boolean ok = outcome == Status.VERIFIED;
            eventPublisher.publishEvent(fit.iuh.evaluation.event.NotifyEvent.toUsers(java.util.List.of(saved.getUserId()), "HISTORY_REVIEWED",
                    ok ? "Lịch sử thi đua đã được xác thực" : "Lịch sử thi đua bị từ chối",
                    "Năm học " + saved.getAcademicYear() + ": " + saved.getContent() + (ok ? "" : ". Lý do: " + note),
                    "/evaluation/my-history", null));
        }
        return Item.of(saved);
    }

    // =====================================================================
    // LỊCH SỬ TẬP THỂ ĐƠN VỊ
    // =====================================================================

    @Transactional(readOnly = true)
    public List<Item> unitHistory(String departmentId) {
        User me = me();
        if (!isAdmin() && !sameDepartment(me, departmentId))
            throw new AppException(ErrorCode.UNAUTHORIZED, "Chỉ xem được lịch sử tập thể của đơn vị mình.");
        return records.findBySubjectTypeAndDepartmentIdOrderByAcademicYearDescCreatedAtAsc(SubjectType.UNIT, departmentId)
                .stream().map(Item::of).toList();
    }

    @Transactional
    public Item createUnit(String departmentId, Item input) {
        User me = requireUnitEditor(departmentId);
        AchievementRecord r = AchievementRecord.builder()
                .subjectType(SubjectType.UNIT).departmentId(departmentId)
                .source(isAdmin() ? Source.TCHC_IMPORT : Source.SELF_DECLARED)
                .status(Status.PENDING).createdBy(me.getPersonalId()).build();
        apply(r, input);
        return Item.of(records.save(stamp(r, true)));
    }

    @Transactional
    public Item updateUnit(String departmentId, String id, Item input) {
        requireUnitEditor(departmentId);
        AchievementRecord r = unitRecord(departmentId, id);
        apply(r, input);
        resetReview(r);
        return Item.of(records.save(stamp(r, false)));
    }

    @Transactional
    public void deleteUnit(String departmentId, String id) {
        requireUnitEditor(departmentId);
        AchievementRecord r = unitRecord(departmentId, id);
        if (r.getStatus() == Status.VERIFIED && !isAdmin())
            throw new AppException(ErrorCode.INVALID_REQUEST, "Dòng đã được xác thực, không thể xóa.");
        records.delete(r);
    }

    // =====================================================================
    // HELPERS
    // =====================================================================

    /** Chuẩn hóa và kiểm tra dữ liệu nhập, ghi vào record (không đổi chủ thể / nguồn / trạng thái). */
    void apply(AchievementRecord r, Item in) {
        if (in == null || in.kind() == null) throw new AppException(ErrorCode.INVALID_REQUEST, "Thiếu loại (xếp loại / danh hiệu / khen thưởng).");
        String text = in.content() != null ? in.content().trim() : "";
        AchievementCode code = in.code() != null ? in.code() : guessCode(in.kind(), r.getSubjectType(), text);
        if (!code.fits(in.kind(), r.getSubjectType()))
            throw new AppException(ErrorCode.INVALID_REQUEST, "Mã \"" + code.name() + "\" không phù hợp với loại dòng hoặc đối tượng.");
        if (code != AchievementCode.OTHER) text = code.getLabel();
        if (text.isEmpty() || text.length() > 500)
            throw new AppException(ErrorCode.INVALID_REQUEST, "Nội dung bắt buộc, tối đa 500 ký tự.");
        if (in.decisionDate() != null && in.decisionDate().isAfter(LocalDate.now()))
            throw new AppException(ErrorCode.INVALID_REQUEST, "Ngày quyết định không được ở tương lai.");

        r.setKind(in.kind());
        r.setAcademicYear(year(in.academicYear()));
        r.setCode(code);
        r.setContent(text);
        r.setDecisionNumber(limit(in.decisionNumber(), 200, "Số quyết định"));
        r.setDecisionDate(in.decisionDate());
        r.setIssuingAuthority(limit(in.issuingAuthority(), 255, "Cơ quan ban hành"));
    }

    /** Nội dung trùng nhãn của một mã chuẩn (không phân biệt hoa thường) thì dùng mã đó, ngược lại OTHER. */
    static AchievementCode guessCode(Kind kind, SubjectType subject, String content) {
        for (AchievementCode c : AchievementCode.values()) {
            if (c != AchievementCode.OTHER && c.fits(kind, subject) && c.getLabel().equalsIgnoreCase(content)) return c;
        }
        return AchievementCode.OTHER;
    }

    /**
     * Một năm một danh hiệu cá nhân (CSTĐCS đã gồm LĐTT): năm đã có CSTĐCS thì không thêm LĐTT; thêm CSTĐCS thì bỏ dòng LĐTT
     * chưa xác thực cùng năm (dòng LĐTT đã xác thực bỏ khi CSTĐCS được xác thực). Dòng bị từ chối không tính.
     */
    private void oneTitlePerYear(AchievementRecord r) {
        oneTitlePerYear(r, new ArrayList<>());
    }

    private void oneTitlePerYear(AchievementRecord r, List<AchievementRecord> pending) {
        if (r.getSubjectType() != SubjectType.PERSON || r.getCode() == null || !r.getCode().countsAsLdtt()) return;
        List<AchievementRecord> same = sameYearTitles(r, pending);
        if (r.getCode() == AchievementCode.LAO_DONG_TIEN_TIEN && same.stream().anyMatch(x -> x.getCode() == AchievementCode.CHIEN_SI_THI_DUA_CO_SO))
            throw new AppException(ErrorCode.INVALID_REQUEST, "Năm học " + r.getAcademicYear()
                    + " đã có Chiến sĩ thi đua cơ sở (đã gồm Lao động tiên tiến) — không thêm Lao động tiên tiến.");
        if (r.getCode() == AchievementCode.CHIEN_SI_THI_DUA_CO_SO) {
            List<AchievementRecord> drop = same.stream()
                    .filter(x -> x.getCode() == AchievementCode.LAO_DONG_TIEN_TIEN && x.getStatus() != Status.VERIFIED).toList();
            drop.stream().filter(x -> x.getId() != null).forEach(records::delete);
            pending.removeIf(drop::contains);
        }
    }

    /** Dòng danh hiệu LĐTT / CSTĐCS khác của cùng người, cùng năm (đã lưu + đang nhập), trừ dòng bị từ chối. */
    private List<AchievementRecord> sameYearTitles(AchievementRecord r, List<AchievementRecord> pending) {
        List<AchievementRecord> all = new ArrayList<>(records.findByUserIdOrderByAcademicYearDescCreatedAtAsc(r.getUserId()));
        all.addAll(pending);
        return all.stream().filter(x -> x != r && (r.getId() == null || !r.getId().equals(x.getId()))
                && x.getSubjectType() == SubjectType.PERSON && Objects.equals(x.getAcademicYear(), r.getAcademicYear())
                && x.getStatus() != Status.REJECTED && x.getCode() != null && x.getCode().countsAsLdtt()).toList();
    }

    private static void resetReview(AchievementRecord r) {
        if (r.getSource() == Source.SYSTEM)
            throw new AppException(ErrorCode.INVALID_REQUEST, "Dòng do hệ thống ghi nhận, không thể sửa.");
        r.setStatus(Status.PENDING);
        r.setReviewNote(null);
        r.setReviewedBy(null);
        r.setReviewedAt(null);
    }

    private static AchievementRecord stamp(AchievementRecord r, boolean created) {
        Instant now = Instant.now();
        if (created) r.setCreatedAt(now);
        r.setUpdatedAt(now);
        return r;
    }

    private static String key(Kind kind, String year, String content) {
        return kind + "|" + year + "|" + content.toLowerCase();
    }

    private AchievementRecord ownPersonal(String id) {
        AchievementRecord r = records.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Không tìm thấy dòng lịch sử."));
        if (r.getSubjectType() != SubjectType.PERSON || !Objects.equals(r.getUserId(), me().getId()))
            throw new AppException(ErrorCode.UNAUTHORIZED);
        if (r.getSource() == Source.SYSTEM)
            throw new AppException(ErrorCode.INVALID_REQUEST, "Dòng do hệ thống ghi nhận, không thể sửa hoặc xóa.");
        return r;
    }

    private AchievementRecord unitRecord(String departmentId, String id) {
        AchievementRecord r = records.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Không tìm thấy dòng lịch sử."));
        if (r.getSubjectType() != SubjectType.UNIT || !Objects.equals(r.getDepartmentId(), departmentId))
            throw new AppException(ErrorCode.UNAUTHORIZED);
        if (r.getSource() == Source.SYSTEM)
            throw new AppException(ErrorCode.INVALID_REQUEST, "Dòng do hệ thống ghi nhận, không thể sửa hoặc xóa.");
        return r;
    }

    private User requireUnitEditor(String departmentId) {
        User me = me();
        if (departmentId == null || departmentId.isBlank())
            throw new AppException(ErrorCode.INVALID_REQUEST, "Thiếu đơn vị.");
        if (!isAdmin() && !(hasAny(UNIT_EDITOR_ROLES) && sameDepartment(me, departmentId)))
            throw new AppException(ErrorCode.UNAUTHORIZED, "Chỉ lãnh đạo / thư ký đơn vị được nhập lịch sử tập thể của đơn vị mình.");
        return me;
    }

    private String reviewDepartment(User me, String requested) {
        if (isAdmin()) {
            if (requested == null || requested.isBlank())
                throw new AppException(ErrorCode.INVALID_REQUEST, "Thiếu đơn vị cần xem.");
            return requested;
        }
        if (!hasAny(UNIT_LEADER_ROLES) || me.getDepartment() == null)
            throw new AppException(ErrorCode.UNAUTHORIZED, "Chỉ lãnh đạo đơn vị được duyệt lịch sử thi đua.");
        return me.getDepartment().getId();
    }

    private static boolean sameDepartment(User me, String departmentId) {
        return departmentId != null && me.getDepartment() != null && departmentId.equals(me.getDepartment().getId());
    }

    private static boolean isAdmin() {
        return hasAny(ADMIN_ROLES);
    }

    private static boolean hasAny(Set<String> roles) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) return false;
        for (GrantedAuthority a : auth.getAuthorities()) if (roles.contains(a.getAuthority())) return true;
        return false;
    }

    private User me() {
        return users.findByPersonalId(SecurityContextHolder.getContext().getAuthentication().getName())
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));
    }

    static String year(String value) {
        var m = value == null ? null : YEAR.matcher(value.trim());
        if (m == null || !m.matches() || Integer.parseInt(m.group(2)) != Integer.parseInt(m.group(1)) + 1)
            throw new AppException(ErrorCode.INVALID_REQUEST, "Năm học phải có dạng 2024-2025.");
        return value.trim();
    }

    private static String limit(String value, int max, String label) {
        if (value == null || value.isBlank()) return null;
        if (value.trim().length() > max) throw new AppException(ErrorCode.INVALID_REQUEST, label + " tối đa " + max + " ký tự.");
        return value.trim();
    }
}
