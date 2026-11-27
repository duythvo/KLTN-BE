package fit.iuh.evaluation.policy;

import fit.iuh.evaluation.entity.PartyCell;
import fit.iuh.evaluation.entity.PersonalEvaluation;
import fit.iuh.evaluation.repository.PartyCellRepository;
import fit.iuh.shared.entity.User;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

/**
 * Phạm vi quyền trên hồ sơ tự đánh giá cá nhân — nguồn duy nhất cho câu hỏi "ai được xem / duyệt / trả về / nhận xét
 * hồ sơ nào". Thời điểm được phép (mốc hạn) nằm ở {@link DossierWindowPolicy}.
 *
 * <ul>
 *   <li>Toàn trường (ADMIN, QTV hệ thống, TC-HC): mọi đơn vị.</li>
 *   <li>Hội đồng trường: xem mọi hồ sơ (thẩm định cấp trường), không duyệt / trả về ở cấp đơn vị.</li>
 *   <li>Lãnh đạo / thư ký / QTV khoa: chỉ đơn vị của mình. Duyệt / trả về: trưởng khoa, trưởng đơn vị.</li>
 *   <li>Chi bộ (bí thư, chi ủy viên): chỉ chi bộ của mình (users.party_cell_id hoặc chi bộ mình làm bí thư),
 *       chỉ hồ sơ viên chức quản lý là Đảng viên (Mẫu 03).</li>
 *   <li>Không ai tự duyệt / tự trả về / tự nhận xét hồ sơ của chính mình — trừ trưởng đơn vị (departments.head_user_id)
 *       được tự rà soát, duyệt hoặc trả về hồ sơ của mình (bước duyệt chỉ kiểm tra hình thức; họp và bỏ phiếu mới quyết định).</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
public class EvaluationAccessPolicy {

    public static final Set<String> SCHOOL = Set.of("ROLE_ADMIN", "ROLE_ADMIN_TCHC");
    /** @deprecated 2026-11-27: thành viên Hội đồng trường là tạm thời theo đợt — dùng {@link #isCouncilMember()}. */
    @Deprecated
    public static final Set<String> COUNCIL = Set.of("ROLE_TV_HOI_DONG_TRUONG", "ROLE_CHU_TICH_HD_TRUONG", "ROLE_HOI_DONG_THI_DUA_TRUONG");
    public static final Set<String> UNIT = Set.of("ROLE_QUAN_TRI_VIEN_KHOA");
    public static final Set<String> UNIT_APPROVERS = Set.of("ROLE_QUAN_TRI_VIEN_KHOA");
    public static final Set<String> PARTY = Set.of("ROLE_BI_THU_CHI_BO");

    private final PartyCellRepository partyCells;
    private final fit.iuh.shared.repository.user.UserRepository users;

    // ── vai trò của người đang đăng nhập ─────────────────────────────────────

    public boolean has(Set<String> roles) {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getAuthorities().stream().anyMatch(a -> roles.contains(a.getAuthority()));
    }

    public boolean isSchool() {
        return has(SCHOOL);
    }

    // ── dữ kiện ─────────────────────────────────────────────────────────────

    public static String departmentOf(User u) {
        return u != null && u.getDepartment() != null ? u.getDepartment().getId() : null;
    }

    /** Trưởng đơn vị của chính đơn vị mình (departments.head_user_id). */
    public static boolean isUnitHead(User u) {
        return u != null && u.getDepartment() != null && u.getId() != null && u.getId().equals(u.getDepartment().getHeadUserId());
    }

    /**
     * Được tự rà soát và duyệt / trả về hồ sơ của chính mình (bước duyệt chỉ là rà soát thiếu sót trước khi vào danh sách
     * bình xét — quyết định 2026-11-21): trưởng đơn vị đã gán; đơn vị chưa gán trưởng đơn vị thì người có vai trò
     * Trưởng khoa / Trưởng đơn vị trong đơn vị đó.
     */
    public boolean canSelfReview(User actor) {
        if (isUnitHead(actor)) return true;
        return actor != null && actor.getDepartment() != null && actor.getDepartment().getHeadUserId() == null && has(UNIT_APPROVERS);
    }

    /** Mẫu 03: chi bộ chỉ nhận xét viên chức QUẢN LÝ là Đảng viên. */
    public static boolean needsPartyReview(PersonalEvaluation e) {
        return Boolean.TRUE.equals(e.getIsManager()) && Boolean.TRUE.equals(e.getIsPartyMember());
    }

    /** Các chi bộ người này phụ trách: chi bộ sinh hoạt (users.party_cell_id) + chi bộ mình là bí thư. */
    /**
     * Kiểm tra trước khi phát hành đợt (cảnh báo TC-HC, không chặn): đơn vị có viên chức kê khai nhưng không có trưởng đơn vị
     * duyệt; viên chức quản lý là Đảng viên chưa gán chi bộ hoặc chi bộ không có ai (khác chính họ) nhận xét Mẫu 03.
     */
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public java.util.List<String> approvalGaps() {
        java.util.List<User> all = users.findActiveWithRoles();
        java.util.List<User> staff = all.stream().filter(u -> u.getDepartment() != null && u.isEvaluatedStaff()).toList();
        java.util.List<String> gaps = new java.util.ArrayList<>();
        Set<String> withApprover = new HashSet<>();
        for (User u : all)
            if (u.getDepartment() != null && (isUnitHead(u) || hasRole(u, "QUAN_TRI_VIEN_KHOA")))
                withApprover.add(u.getDepartment().getId());
        staff.stream().map(User::getDepartment).filter(d -> !withApprover.contains(d.getId()))
                .map(d -> d.getDepartmentName()).distinct()
                .forEach(name -> gaps.add("Đơn vị " + name + " chưa có trưởng đơn vị — không ai duyệt được hồ sơ."));
        for (User s : staff) {
            if (!Boolean.TRUE.equals(s.getIsManager()) || !Boolean.TRUE.equals(s.getIsPartyMember())) continue;
            String cell = s.getPartyCellId();
            if (cell == null || cell.isBlank()) {
                gaps.add(s.getFullName() + " (quản lý, Đảng viên) chưa được gán chi bộ — không ai nhận xét Mẫu 03 được.");
                continue;
            }
            String secretary = partyCells.findById(cell).map(PartyCell::getSecretaryId).orElse(null);
            boolean reviewer = all.stream().anyMatch(u -> !u.getId().equals(s.getId())
                    && hasRole(u, "BI_THU_CHI_BO")
                    && (cell.equals(u.getPartyCellId()) || u.getId().equals(secretary)));
            if (!reviewer) gaps.add("Chi bộ của " + s.getFullName() + " chưa có bí thư / chi ủy viên (khác người này) để nhận xét Mẫu 03.");
        }
        return gaps;
    }

    private static boolean hasRole(User u, String role) {
        return u.getRoles() != null && u.getRoles().stream().anyMatch(r -> role.equals(r.getName()));
    }

    public Set<String> partyCellsOf(User actor) {
        Set<String> cells = new HashSet<>();
        if (actor == null) return cells;
        if (actor.getPartyCellId() != null && !actor.getPartyCellId().isBlank()) cells.add(actor.getPartyCellId());
        partyCells.findBySecretaryId(actor.getId()).stream().map(PartyCell::getId).forEach(cells::add);
        return cells;
    }

    private static boolean same(User a, User b) {
        return a != null && b != null && Objects.equals(a.getId(), b.getId());
    }

    private static boolean sameDepartment(User actor, User target) {
        String d = departmentOf(actor);
        return d != null && d.equals(departmentOf(target));
    }

    /** Người đang đăng nhập (theo mã nhân sự trong token). */
    /** Hội đồng trường (thành viên tạm thời theo đợt); null trong test cũ. */
    private fit.iuh.evaluation.council.SchoolCouncilRepository schoolCouncils;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setSchoolCouncils(fit.iuh.evaluation.council.SchoolCouncilRepository schoolCouncils) { this.schoolCouncils = schoolCouncils; }

    /**
     * Người đang đăng nhập có tên trong một Hội đồng trường (đang diễn ra hoặc đã qua): được xem dữ liệu cấp trường / hồ sơ các khoa.
     * Thay cho vai trò cố định TV_HOI_DONG_TRUONG / CHU_TICH_HD_TRUONG (đã bỏ 2026-11-27). Bỏ phiếu còn kiểm thêm đúng đợt + GĐ4.
     */
    public boolean isCouncilMember() {
        if (schoolCouncils == null || SecurityContextHolder.getContext().getAuthentication() == null) return false;
        return users.findByPersonalId(SecurityContextHolder.getContext().getAuthentication().getName())
                .map(u -> schoolCouncils.existsMember(u.getId())).orElse(false);
    }

    /** Có tên trong Hội đồng trường của đợt {@code periodId}: xem chi tiết đợt đó và hồ sơ các khoa của đợt (đang diễn ra hoặc đã qua). */
    public boolean isCouncilMemberOf(String periodId) {
        if (schoolCouncils == null || periodId == null || SecurityContextHolder.getContext().getAuthentication() == null) return false;
        var council = schoolCouncils.findByPeriodId(periodId).orElse(null);
        if (council == null) return false;
        return users.findByPersonalId(SecurityContextHolder.getContext().getAuthentication().getName())
                .map(u -> council.getMemberIds().contains(u.getId())).orElse(false);
    }

    /** Hồ sơ đơn vị (thư ký cuộc họp chọn trên hồ sơ); null trong test cũ. */
    private fit.iuh.evaluation.repository.EmulationDossierRepository dossiers;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setDossiers(fit.iuh.evaluation.repository.EmulationDossierRepository dossiers) { this.dossiers = dossiers; }

    /** Điều hành cuộc họp bình xét (mở / đóng / huỷ vòng, phiếu giấy, xếp loại lại): Trưởng đơn vị, thư ký, thư ký cuộc họp của đơn vị. */
    public boolean canOperateMeeting(String periodId, String departmentId) {
        User me = currentUser();
        boolean sameUnit = departmentId != null && departmentId.equals(departmentOf(me));
        return sameUnit && has(UNIT_APPROVERS); // bình xét online (2026-11-25): Trưởng đơn vị làm toàn bộ giai đoạn này
    }

    public void requireMeetingOperator(String periodId, String departmentId) {
        if (canOperateMeeting(periodId, departmentId)) return;
        throw new fit.iuh.shared.exception.AppException(fit.iuh.shared.exception.ErrorCode.UNAUTHORIZED,
                "Chỉ Trưởng đơn vị được điều hành bình xét của đơn vị.");
    }

    public User currentUser() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) throw new fit.iuh.shared.exception.AppException(fit.iuh.shared.exception.ErrorCode.UNAUTHENTICATED);
        return users.findByPersonalId(auth.getName()).or(() -> users.findById(auth.getName()))
                .orElseThrow(() -> new fit.iuh.shared.exception.AppException(fit.iuh.shared.exception.ErrorCode.UNAUTHORIZED));
    }

    /**
     * Dữ liệu cấp đơn vị (đánh giá đơn vị, hồ sơ thi đua, phiên bỏ phiếu đơn vị): toàn trường / hội đồng trường thao tác mọi
     * đơn vị (quyền theo vai trò đã giới hạn ở controller); còn lại chỉ đơn vị của chính mình.
     */
    public void requireDepartment(String departmentId) {
        if (isSchool() || isCouncilMember()) return;
        if (departmentId != null && departmentId.equals(departmentOf(currentUser()))) return;
        throw new fit.iuh.shared.exception.AppException(fit.iuh.shared.exception.ErrorCode.UNAUTHORIZED,
                "Chỉ xem hoặc thao tác được dữ liệu của đơn vị mình.");
    }

    // ── xem ─────────────────────────────────────────────────────────────────

    public boolean canViewDepartment(User actor, String departmentId) {
        if (isSchool() || isCouncilMember()) return true;
        return has(UNIT) && departmentId != null && departmentId.equals(departmentOf(actor));
    }

    public boolean canViewEvaluation(User actor, PersonalEvaluation e, User target) {
        if (same(actor, target) || isSchool() || isCouncilMember()) return true;
        if (has(UNIT) && sameDepartment(actor, target)) return true;
        return has(PARTY) && needsPartyReview(e) && e.getPartyCellId() != null && partyCellsOf(actor).contains(e.getPartyCellId());
    }

    // ── thao tác (null = được phép, ngược lại là lý do) ──────────────────────

    public String approveBlock(User actor, User target) {
        if (same(actor, target)) {
            return canSelfReview(actor) ? null
                    : "Không thể tự duyệt hồ sơ của chính mình (chỉ trưởng đơn vị được tự rà soát và duyệt hồ sơ của mình).";
        }
        // Chỉ trưởng đơn vị duyệt (cấp Trường đã có bước thẩm định riêng)
        if (has(UNIT_APPROVERS) && sameDepartment(actor, target)) return null;
        return "Chỉ duyệt được hồ sơ cán bộ thuộc đơn vị của mình.";
    }

    public String returnBlock(User actor, PersonalEvaluation e, User target) {
        if (same(actor, target)) {
            return canSelfReview(actor) ? null : "Không thể tự trả về hồ sơ của chính mình.";
        }
        // Chỉ trưởng đơn vị trả về (chi bộ ghi ý kiến vào nhận xét; TC-HC không trả về ở bước đơn vị)
        if (has(UNIT_APPROVERS) && sameDepartment(actor, target)) return null;
        return "Chỉ trưởng đơn vị được trả về hồ sơ.";
    }

    public String partyReviewBlock(User actor, PersonalEvaluation e) {
        if (actor != null && actor.getId().equals(e.getUserId())) {
            return "Không thể tự nhận xét hồ sơ của chính mình — chi ủy viên khác trong chi bộ nhận xét.";
        }
        if (!needsPartyReview(e)) return "Chi bộ chỉ nhận xét viên chức quản lý là Đảng viên (Mẫu 03).";
        if (e.getPartyCellId() == null) return "Cán bộ chưa được gán chi bộ — liên hệ quản trị để cập nhật.";
        if (isSchool()) return null;
        if (has(PARTY) && partyCellsOf(actor).contains(e.getPartyCellId())) return null;
        return "Chỉ nhận xét được cán bộ thuộc chi bộ của mình.";
    }
}
