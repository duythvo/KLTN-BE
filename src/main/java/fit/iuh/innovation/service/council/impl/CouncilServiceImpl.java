package fit.iuh.innovation.service.council.impl;

import fit.iuh.innovation.dto.request.council.*;
import fit.iuh.innovation.dto.response.council.*;
import fit.iuh.innovation.entity.*;
import fit.iuh.innovation.entity.enums.*;
import fit.iuh.innovation.entity.enums.CouncilRole;
import fit.iuh.innovation.entity.enums.CouncilStatus;
import fit.iuh.innovation.entity.enums.InnovationRoundStatus;
import fit.iuh.innovation.entity.enums.InnovationStatus;
import fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum;
import fit.iuh.innovation.mapper.CouncilMapper;
import fit.iuh.innovation.repository.council.CouncilInnovationRepository;
import fit.iuh.innovation.repository.council.CouncilMemberRepository;
import fit.iuh.innovation.repository.council.CouncilRepository;
import fit.iuh.innovation.repository.council.ReviewScoreRepository;
import fit.iuh.innovation.repository.innovation.InnovationRepository;
import fit.iuh.innovation.repository.innovation.InnovationRoundRepository;
import fit.iuh.innovation.service.council.CouncilService;
import fit.iuh.innovation.service.council.support.CouncilSchedule;
import fit.iuh.innovation.service.council.support.CouncilScoringRules;
import fit.iuh.innovation.service.council.support.ScoreDeviationRules;
import fit.iuh.innovation.service.innovation.support.InnovationSchedule;
import fit.iuh.shared.constant.PredefinedRole;
import fit.iuh.shared.dto.response.PageResponse;
import fit.iuh.shared.entity.Department;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.repository.department.DepartmentRepository;
import fit.iuh.shared.repository.user.UserRepository;
import java.time.Year;
import java.util.*;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/**
 * Cài đặt {@link CouncilService}.
 *
 * <p>Hai quy tắc chốt kết quả (dùng chung cho hội đồng Khoa và hội đồng Trường chấm điểm):
 *
 * <ul>
 *   <li><b>Quy tắc 1</b> – đủ phiếu của mọi thành viên, trung bình ≥ điểm đạt, không còn phiếu lệch
 *       chờ xử lý → duyệt ngay ({@link #approveIfAllScored}).
 *   <li><b>Quy tắc 2</b> – hết hạn chấm → chốt theo phiếu đã có: đủ phiếu và trung bình ≥ điểm đạt
 *       là đạt, còn lại không đạt; phiếu lệch chưa xử lý ghi "quá hạn" ({@link #settleCouncil}).
 * </ul>
 *
 * Hội đồng Khoa đóng xong thì bài đạt được chia đều sang các hội đồng Trường của đợt.
 *
 * <p>Hội đồng Trường còn dùng biểu quyết cũ được giao cho {@code SchoolVotingService}.
 */
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class CouncilServiceImpl implements CouncilService {
    @jakarta.persistence.PersistenceContext private jakarta.persistence.EntityManager entityManager;
    CouncilRepository councilRepository;
    CouncilMemberRepository councilMemberRepository;
    CouncilInnovationRepository councilInnovationRepository;
    ReviewScoreRepository reviewScoreRepository;
    DepartmentRepository departmentRepository;
    UserRepository userRepository;
    InnovationRepository innovationRepository;
    InnovationRoundRepository innovationRoundRepository;
    CouncilMapper councilMapper;
    fit.iuh.innovation.service.council.SchoolVotingService schoolVoting;
    fit.iuh.innovation.service.council.CouncilDistributionService distribution;
    fit.iuh.innovation.repository.AdminAuditRepository audit;
    fit.iuh.notification.service.NotificationService notifications;

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(
            value = {"councils", "innovations", "innovation"},
            allEntries = true)
    public CouncilResponse createDepartmentCouncil(CouncilCreateRequest request) {
        if (request.level() != ReviewCouncilLevelEnum.KHOA) {
            throw new AppException(ErrorCode.ROLE_NOT_ALLOWED);
        }

        if (!StringUtils.hasText(request.departmentId())) {
            throw new AppException(ErrorCode.DEPARTMENT_NOT_EXISTED);
        }

        Department department =
                departmentRepository
                        .findById(request.departmentId())
                        .orElseThrow(() -> new AppException(ErrorCode.DEPARTMENT_NOT_EXISTED));

        User creator = getCurrentUser();
        if (!isGlobalUser(creator)
                && (creator.getDepartment() == null
                        || !department.getId().equals(creator.getDepartment().getId()))) {
            throw new AppException(ErrorCode.COUNCIL_DEPARTMENT_SCOPE_DENIED);
        }

        return createCouncil(request, ReviewCouncilLevelEnum.KHOA, department);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(value = "councils", allEntries = true)
    public CouncilResponse createSchoolCouncil(CouncilCreateRequest request) {
        if (request.level() != ReviewCouncilLevelEnum.TRUONG) {
            throw new AppException(ErrorCode.ROLE_NOT_ALLOWED);
        }

        User creator = getCurrentUser();
        if (!hasAnyRole(
                creator, PredefinedRole.QUAN_TRI_VIEN_QLKH_HTQT, PredefinedRole.ADMIN_ROLE)) {
            throw new AppException(ErrorCode.COUNCIL_MANAGE_DENIED);
        }

        return createCouncil(request, ReviewCouncilLevelEnum.TRUONG, null);
    }

    /**
     * Luồng tạo chung cho HĐ cấp Khoa / Trường (hàm gọi đã kiểm quyền). Thứ tự: đợt hợp lệ -> lịch
     * nằm trong giai đoạn chấm -> cơ cấu thành viên -> từng thành viên -> lưu. Chạy trong
     * transaction của hàm gọi: lỗi ở bất kỳ bước nào đều rollback toàn bộ.
     */
    private CouncilResponse createCouncil(
            CouncilCreateRequest request, ReviewCouncilLevelEnum level, Department department) {
        return councilMapper.toCouncilResponse(
                createCouncilEntity(request, level, department, true));
    }

    /**
     * Tạo hội đồng. Mỗi cấp được lập nhiều hội đồng trong một đợt (2026-12-08); một sáng kiến vẫn
     * chỉ thuộc một hội đồng mỗi cấp. {@code autoAssign}: phân bổ ngay các sáng kiến đang chờ vào
     * các hội đồng đang hoạt động cùng cấp (chia đều).
     */
    private Council createCouncilEntity(
            CouncilCreateRequest request,
            ReviewCouncilLevelEnum level,
            Department department,
            boolean autoAssign) {
        InnovationRound round =
                innovationRoundRepository
                        .findForCouncilCreation(request.roundId())
                        .orElseThrow(() -> new AppException(ErrorCode.INNOVATION_ROUND_NOT_FOUND));
        validateRoundForCouncil(round);
        validateFinishAt(request.finishAt());

        CouncilSchedule.Window schedule =
                CouncilSchedule.resolve(
                        round,
                        level,
                        department == null ? null : department.getId(),
                        request.startDate(),
                        request.endDate(),
                        request.finishAt(),
                        null,
                        InnovationSchedule.today());

        validateCouncilMembers(request.members());

        String code = generateOrValidateCode(request.code(), level, department);

        Council council =
                Council.builder()
                        .code(code)
                        .name(request.name())
                        .startDate(schedule.startDate())
                        .endDate(schedule.endDate())
                        .finishAt(schedule.finishAt())
                        .reviewCouncilLevelEnum(level)
                        .status(CouncilStatus.NEW)
                        .department(department)
                        .innovationRound(round)
                        .councilMembers(new HashSet<>())
                        .councilInnovations(new HashSet<>())
                        .build();

        addMembersToCouncil(council, request.members());
        // HĐ Khoa chỉ lập trong thời gian chấm cấp Khoa,
        // HĐ Trường chỉ lập trong thời gian chấm cấp Trường
        if (!InnovationSchedule.canScore(
                round,
                level,
                department == null ? null : department.getId(),
                InnovationSchedule.today()))
            throw new AppException(
                    ErrorCode.SCORING_WINDOW_CLOSED,
                    level == ReviewCouncilLevelEnum.TRUONG
                            ? "Chỉ thành lập hội đồng Trường trong thời gian chấm cấp Trường của đợt."
                            : "Chỉ thành lập hội đồng Khoa trong thời gian chấm cấp Khoa của đợt.");

        Council savedCouncil =
                saveCouncilWithUniqueCode(
                        council, StringUtils.hasText(request.code()), level, department);
        // thêm một hội đồng khi đã có hội đồng khác:
        // chia lại cả bài chưa ai chấm để hội đồng mới không trống
        if (autoAssign)
            distribution.distribute(
                    round.getId(),
                    level,
                    department == null ? null : department.getId(),
                    true,
                    getCurrentUser().getPersonalId());
        return savedCouncil;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(
            value = {"councils", "innovations", "innovation"},
            allEntries = true)
    public CouncilResponse updateCouncil(String councilId, CouncilUpdateRequest request) {
        Council council =
                councilRepository
                        .lockById(councilId)
                        .orElseThrow(() -> new AppException(ErrorCode.COUNCIL_NOT_EXISTED));
        assertCanManage(council);

        if (council.getStatus() == CouncilStatus.COMPLETED
                || council.getStatus() == CouncilStatus.CANCELLED) {
            throw new AppException(ErrorCode.COUNCIL_COMPLETED_CANNOT_MODIFY);
        }

        if (StringUtils.hasText(request.name())) {
            council.setName(request.name());
        }
        if (request.changesSchedule()) {
            updateCouncilSchedule(council, request);
        }
        if (request.status() != null && request.status() != council.getStatus()) {
            assertStatusTransition(council.getStatus(), request.status());
            if (request.status() == CouncilStatus.COMPLETED) return completeCouncil(councilId);
            council.setStatus(request.status());
        }

        Council savedCouncil = councilRepository.save(council);
        return councilMapper.toCouncilResponse(savedCouncil);
    }

    /**
     * Đổi lịch làm việc: đầu mút không gửi thì giữ giá trị hiện tại, sau đó kiểm lại toàn bộ bất
     * biến với giai đoạn chấm HIỆN TẠI của đợt (đợt có thể đã được sửa sau khi tạo HĐ).
     */
    private void updateCouncilSchedule(Council council, CouncilUpdateRequest request) {
        validateFinishAt(request.finishAt());
        CouncilSchedule.Window schedule =
                CouncilSchedule.resolve(
                        council.getInnovationRound(),
                        council.getReviewCouncilLevelEnum(),
                        departmentOf(council),
                        request.startDate(),
                        request.endDate(),
                        request.finishAt(),
                        CouncilSchedule.windowOf(council),
                        InnovationSchedule.today());
        council.setStartDate(schedule.startDate());
        council.setEndDate(schedule.endDate());
        council.setFinishAt(schedule.finishAt());
    }

    @Override
    @Transactional(readOnly = true)
    public CouncilResponse getCouncil(String councilId) {
        Council council =
                councilRepository
                        .findDetailById(councilId)
                        .orElseThrow(() -> new AppException(ErrorCode.COUNCIL_NOT_EXISTED));
        assertCanView(council);
        return councilResponses(List.of(council)).getFirst();
    }

    @Override
    @Transactional(readOnly = true)
    @Cacheable(
            value = "councils",
            key =
                    "'user:' + (T(org.springframework.security.core.context.SecurityContextHolder).getContext().getAuthentication()?.getName() ?: 'anon') + ':' + (#roundId != null ? #roundId : 'all') + ':' + (#level != null ? #level : 'all') + ':' + (#departmentId != null ? #departmentId : 'all') + ':' + (#status != null ? #status : 'all') + ':' + (#keyword != null ? #keyword : 'all') + ':' + (#active != null ? #active : 'all') + ':' + #pageable.pageNumber + ':' + #pageable.pageSize")
    public PageResponse<CouncilResponse> getCouncils(
            String level,
            String departmentId,
            String roundId,
            String status,
            String keyword,
            Boolean active,
            Pageable pageable) {
        User currentUser = getCurrentUser();
        boolean viewerIsGlobal = isGlobalUser(currentUser);
        String viewerDepartmentId =
                currentUser.getDepartment() != null
                                && hasAnyRole(currentUser, PredefinedRole.QUAN_TRI_VIEN_KHOA)
                        ? currentUser.getDepartment().getId()
                        : "";

        Page<Council> page =
                councilRepository.searchCouncils(
                        CouncilRepository.escapeLike(keyword),
                        level,
                        departmentId,
                        roundId,
                        status,
                        active,
                        viewerIsGlobal ? null : currentUser.getId(),
                        viewerIsGlobal ? null : viewerDepartmentId,
                        viewerIsGlobal,
                        pageable);
        List<CouncilResponse> responses = councilResponses(page.getContent());

        return PageResponse.<CouncilResponse>builder()
                .content(responses)
                .pageNumber(page.getNumber())
                .pageSize(page.getSize())
                .totalElements(page.getTotalElements())
                .totalPages(page.getTotalPages())
                .hasNext(page.hasNext())
                .hasPrevious(page.hasPrevious())
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<CouncilResponse> getMyCouncils(Pageable pageable) {
        return getMyCouncils(pageable, null, null);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<CouncilResponse> getMyCouncils(
            Pageable pageable, String roundId, ReviewCouncilLevelEnum level) {
        return getMyCouncils(pageable, roundId, level, null, null);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<CouncilResponse> getMyCouncils(
            Pageable pageable,
            String roundId,
            ReviewCouncilLevelEnum level,
            String keyword,
            CouncilStatus status) {
        User currentUser = getCurrentUser();
        String term = keyword == null || keyword.isBlank() ? null : keyword.trim();
        Page<Council> page =
                councilRepository.searchOwn(
                        currentUser.getId(), roundId, level, term, status, pageable);
        List<CouncilResponse> responses = councilResponses(page.getContent());

        return PageResponse.<CouncilResponse>builder()
                .content(responses)
                .pageNumber(page.getNumber())
                .pageSize(page.getSize())
                .totalElements(page.getTotalElements())
                .totalPages(page.getTotalPages())
                .hasNext(page.hasNext())
                .hasPrevious(page.hasPrevious())
                .build();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(value = "councils", allEntries = true)
    public CouncilResponse addMember(String councilId, CouncilMemberCreateRequest request) {
        Council council =
                councilRepository
                        .lockById(councilId)
                        .orElseThrow(() -> new AppException(ErrorCode.COUNCIL_NOT_EXISTED));
        assertCanManage(council);
        requireEditableRoster(council);

        if (council.getStatus() == CouncilStatus.COMPLETED
                || council.getStatus() == CouncilStatus.CANCELLED) {
            throw new AppException(ErrorCode.COUNCIL_COMPLETED_CANNOT_MODIFY);
        }

        User user = loadAssignableUser(request.userId());

        if (councilMemberRepository.existsByCouncil_IdAndUser_Id(councilId, user.getId())) {
            throw new AppException(ErrorCode.DUPLICATE_COUNCIL_MEMBER);
        }

        validateMemberEligibility(council, user, request.role());

        // Vai trò trong HĐ chỉ nằm ở CouncilMember.role,
        // KHÔNG thay đổi user.roles (quyền toàn hệ thống).
        CouncilMember member =
                CouncilMember.builder().council(council).user(user).role(request.role()).build();

        council.getCouncilMembers().add(member);
        try {
            // flush ngay để vi phạm unique (2 request đồng thời) nổ ra tại đây, trong try
            councilMemberRepository.saveAndFlush(member);
        } catch (DataIntegrityViolationException ex) {
            throw new AppException(
                    isLeaderRoleViolation(ex)
                            ? ErrorCode.DUPLICATE_ROLE_IN_COUNCIL
                            : ErrorCode.DUPLICATE_COUNCIL_MEMBER);
        }

        Council updated = councilRepository.save(council);
        return councilMapper.toCouncilResponse(updated);
    }

    @Override
    @Transactional(readOnly = true)
    public List<fit.iuh.innovation.service.council.CouncilDistributionService.Assignable>
            assignableInnovations(String councilId) {
        Council council =
                councilRepository
                        .findById(councilId)
                        .orElseThrow(() -> new AppException(ErrorCode.COUNCIL_NOT_EXISTED));
        assertCanManage(council);
        return distribution.assignable(council);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(value = "councils", allEntries = true)
    public CouncilResponse removeMember(String councilId, String userId) {
        Council council =
                councilRepository
                        .lockById(councilId)
                        .orElseThrow(() -> new AppException(ErrorCode.COUNCIL_NOT_EXISTED));
        assertCanManage(council);
        requireEditableRoster(council);

        if (council.getStatus() == CouncilStatus.COMPLETED
                || council.getStatus() == CouncilStatus.CANCELLED) {
            throw new AppException(ErrorCode.COUNCIL_COMPLETED_CANNOT_MODIFY);
        }

        CouncilMember member =
                councilMemberRepository
                        .findByCouncil_IdAndUser_Id(councilId, userId)
                        .orElseThrow(() -> new AppException(ErrorCode.COUNCIL_MEMBER_NOT_EXISTED));

        // Không gỡ thành viên khi người đó đã chấm điểm (tránh mất dữ liệu do orphanRemoval)
        if (reviewScoreRepository.existsByCouncilMember_Id(member.getId())) {
            throw new AppException(ErrorCode.COUNCIL_MEMBER_HAS_SCORES);
        }

        // bài chưa chấm xong phải còn ≥ 3 người chấm
        for (CouncilInnovation ci : council.getCouncilInnovations()) {
            Innovation idea = ci.getInnovation();
            if (idea == null
                    || !idea.isScore()
                    || idea.getStatus()
                            != CouncilScoringRules.pendingStatus(
                                    council.getReviewCouncilLevelEnum())) continue;
            long left =
                    council.getCouncilMembers().stream()
                            .filter(m -> m != member && m.getUser() != null)
                            .count();
            if (left < fit.iuh.innovation.service.council.support.CouncilPlanner.MIN_REVIEWERS)
                throw new AppException(
                        ErrorCode.COUNCIL_MEMBER_INVALID,
                        "Không thể gỡ: “"
                                + idea.getInnovationName()
                                + "” sẽ chỉ còn "
                                + left
                                + " người chấm hợp lệ (cần ≥ 3). Thêm người trước hoặc chuyển bài sang hội đồng khác.");
        }

        council.getCouncilMembers().remove(member);
        councilMemberRepository.delete(member);

        validateCouncilMembersList(new ArrayList<>(council.getCouncilMembers()));

        Council updated = councilRepository.save(council);
        return councilMapper.toCouncilResponse(updated);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(
            value = {"councils", "innovations", "innovation"},
            allEntries = true)
    public List<CouncilInnovationResponse> assignInnovationsToCouncil(
            String councilId, CouncilAssignInnovationRequest request) {
        Council council =
                councilRepository
                        .findDetailById(councilId)
                        .orElseThrow(() -> new AppException(ErrorCode.COUNCIL_NOT_EXISTED));
        assertCanManage(council);

        if (council.getStatus() == CouncilStatus.COMPLETED
                || council.getStatus() == CouncilStatus.CANCELLED) {
            throw new AppException(ErrorCode.COUNCIL_STATUS_INVALID);
        }

        List<String> requestedIds = request.innovationIds();
        if (requestedIds.stream().distinct().count() != requestedIds.size()) {
            throw new AppException(ErrorCode.DUPLICATE_INNOVATION_IN_REQUEST);
        }

        List<Innovation> innovations = innovationRepository.findAllById(requestedIds);
        if (innovations.size() != requestedIds.size()) {
            throw new AppException(ErrorCode.INNOVATION_NOT_EXISTED);
        }

        // 1. Kiểm tra từng sáng kiến: chưa thuộc hội đồng nào, đúng đợt, đúng trạng thái, đúng khoa
        for (Innovation innovation : innovations) {
            if (councilInnovationRepository.existsByCouncil_IdAndInnovation_Id(
                    councilId, innovation.getId())) {
                throw new AppException(ErrorCode.COUNCIL_INNOVATION_ALREADY_ASSIGNED);
            }

            // Chống phân công cùng một sáng kiến vào nhiều hội đồng khác nhau cùng cấp, cùng đợt
            if (councilInnovationRepository.existsElsewhere(
                    innovation.getId(),
                    council.getReviewCouncilLevelEnum(),
                    council.getInnovationRound() != null
                            ? council.getInnovationRound().getId()
                            : null,
                    councilId)) {
                throw new AppException(ErrorCode.COUNCIL_INNOVATION_ASSIGNED_ELSEWHERE);
            }

            if (council.getInnovationRound() == null
                    || innovation.getInnovationRound() == null
                    || !council.getInnovationRound()
                            .getId()
                            .equals(innovation.getInnovationRound().getId())) {
                throw new AppException(ErrorCode.INVALID_INNOVATION_ROUND);
            }

            // đã kiểm tra không thuộc hội đồng nào khác:
            // bài "Chờ chấm" còn sót lại của hội đồng đã huỷ cũng phân công được
            if (council.getReviewCouncilLevelEnum() == ReviewCouncilLevelEnum.KHOA) {
                if (innovation.getStatus() != InnovationStatus.SUBMITTED
                        && innovation.getStatus() != InnovationStatus.PENDING_KHOA_REVIEW) {
                    throw new AppException(ErrorCode.INVALID_INNOVATION_STATUS);
                }
                if (council.getDepartment() != null
                        && innovation.getUser() != null
                        && innovation.getUser().getDepartment() != null) {
                    if (!council.getDepartment()
                            .getId()
                            .equals(innovation.getUser().getDepartment().getId())) {
                        throw new AppException(ErrorCode.INVALID_INNOVATION_DEPARTMENT);
                    }
                }
            } else if (council.getReviewCouncilLevelEnum() == ReviewCouncilLevelEnum.TRUONG) {
                if (innovation.getStatus() != InnovationStatus.KHOA_APPROVED
                        && innovation.getStatus() != InnovationStatus.PENDING_TRUONG_REVIEW) {
                    throw new AppException(ErrorCode.INVALID_INNOVATION_STATUS);
                }
            }
        }

        InnovationSchedule.requireScoring(
                council.getInnovationRound(),
                council.getReviewCouncilLevelEnum(),
                departmentOf(council),
                InnovationSchedule.today());
        User currentUser = getCurrentUser();
        List<CouncilInnovation> assignedInnovations = new ArrayList<>();

        for (Innovation innovation : innovations) {
            CouncilInnovation councilInnovation =
                    CouncilInnovation.builder()
                            .council(council)
                            .innovation(innovation)
                            .assignedAt(new Date())
                            .assignedBy(currentUser.getPersonalId())
                            .build();

            assignedInnovations.add(councilInnovation);

            // Chuyển trạng thái sáng kiến sang "chờ hội đồng chấm" theo cấp
            if (council.getReviewCouncilLevelEnum() == ReviewCouncilLevelEnum.KHOA) {
                innovation.setStatus(InnovationStatus.PENDING_KHOA_REVIEW);
            } else if (council.getReviewCouncilLevelEnum() == ReviewCouncilLevelEnum.TRUONG) {
                innovation.setStatus(InnovationStatus.PENDING_TRUONG_REVIEW);
            }
        }

        if (council.getStatus() == CouncilStatus.NEW) {
            council.setStatus(CouncilStatus.IN_PROGRESS);
            councilRepository.save(council);
        }

        innovationRepository.saveAll(innovations);
        List<CouncilInnovation> savedAssignments =
                councilInnovationRepository.saveAll(assignedInnovations);

        // báo thành viên hội đồng có bài mới cần chấm (thêm tay, vd. bài nộp trễ)
        var stamp = String.valueOf(System.currentTimeMillis());
        List<fit.iuh.notification.service.NotificationService.Message> news =
                council.getCouncilMembers().stream()
                        .filter(m -> m.getUser() != null)
                        .map(
                                m ->
                                        new fit.iuh.notification.service.NotificationService
                                                .Message(
                                                m.getUser().getId(),
                                                "Hội đồng nhận thêm sáng kiến",
                                                "“"
                                                        + council.getName()
                                                        + "” nhận thêm "
                                                        + savedAssignments.size()
                                                        + " sáng kiến cần chấm.",
                                                fit.iuh.notification.entity.Notification.Type
                                                        .INNOVATION_REASSIGNED,
                                                "/councils/" + council.getId(),
                                                "assign-in:"
                                                        + council.getId()
                                                        + ":"
                                                        + stamp
                                                        + ":"
                                                        + m.getUser().getId()))
                        .toList();
        if (notifications != null && !news.isEmpty()) notifications.send(news);
        // tác giả ngồi trong hội đồng: chỉ cảnh báo (authorMembers > 0), không chặn
        return savedAssignments.stream()
                .map(
                        ci -> {
                            var r = councilMapper.toCouncilInnovationResponse(ci);
                            int authors =
                                    (int)
                                            council.getCouncilMembers().stream()
                                                    .filter(
                                                            m ->
                                                                    CouncilScoringRules.isAuthor(
                                                                            ci.getInnovation(),
                                                                            m.getUser()))
                                                    .count();
                            return new CouncilInnovationResponse(
                                    r.id(),
                                    r.innovationId(),
                                    r.innovationName(),
                                    r.status(),
                                    r.authorName(),
                                    r.departmentName(),
                                    r.assignedAt(),
                                    r.assignedBy(),
                                    r.averageScore(),
                                    r.scoreCount(),
                                    council.getCouncilMembers().size(),
                                    r.canScore(),
                                    r.ownScoreId(),
                                    r.isScore(),
                                    r.coAuthorCount(),
                                    null,
                                    null,
                                    null,
                                    null,
                                    CouncilScoringRules.isAuthor(ci.getInnovation(), currentUser),
                                    authors);
                        })
                .toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(
            value = {"councils", "innovations", "innovation"},
            allEntries = true)
    public void removeInnovationFromCouncil(String councilId, String innovationId) {
        Council council =
                councilRepository
                        .lockById(councilId)
                        .orElseThrow(() -> new AppException(ErrorCode.COUNCIL_NOT_EXISTED));
        assertCanManage(council);
        requireEditableRoster(council);

        if (council.getStatus() == CouncilStatus.COMPLETED) {
            throw new AppException(ErrorCode.COUNCIL_COMPLETED_CANNOT_MODIFY);
        }

        CouncilInnovation councilInnovation =
                councilInnovationRepository
                        .findByCouncil_IdAndInnovation_Id(councilId, innovationId)
                        .orElseThrow(
                                () ->
                                        new AppException(
                                                ErrorCode.INNOVATION_NOT_ASSIGNED_TO_COUNCIL));

        Innovation innovation = councilInnovation.getInnovation();

        reviewScoreRepository.deleteByCouncilMember_Council_IdAndInnovation_Id(
                councilId, innovationId);
        councilInnovationRepository.delete(councilInnovation);

        if (innovation != null && innovation.getStatus() != null) {
            if (council.getReviewCouncilLevelEnum() == ReviewCouncilLevelEnum.KHOA
                    && innovation.getStatus() == InnovationStatus.PENDING_KHOA_REVIEW) {
                innovation.setStatus(InnovationStatus.SUBMITTED);
                innovationRepository.save(innovation);
            } else if (council.getReviewCouncilLevelEnum() == ReviewCouncilLevelEnum.TRUONG
                    && innovation.getStatus() == InnovationStatus.PENDING_TRUONG_REVIEW) {
                innovation.setStatus(InnovationStatus.KHOA_APPROVED);
                innovationRepository.save(innovation);
            }
        }

        if (council.getStatus() == CouncilStatus.IN_PROGRESS
                && councilInnovationRepository.countByCouncil_Id(councilId) == 0) {
            council.setStatus(CouncilStatus.NEW);
            councilRepository.save(council);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<CouncilInnovationResponse> getCouncilInnovations(
            String councilId,
            Pageable pageable,
            String keyword,
            java.util.Collection<InnovationStatus> statuses) {
        Council council =
                councilRepository
                        .findById(councilId)
                        .orElseThrow(() -> new AppException(ErrorCode.COUNCIL_NOT_EXISTED));
        assertCanView(council);

        Page<CouncilInnovation> page =
                councilInnovationRepository.searchByCouncilId(
                        councilId,
                        sanitizeKeyword(keyword),
                        statuses == null || statuses.isEmpty()
                                ? java.util.EnumSet.allOf(InnovationStatus.class)
                                : statuses,
                        pageable);

        // Batch load điểm của cả hội đồng (1 query) thay vì N+1 theo từng dòng
        User viewer = getCurrentUser();
        var schoolSummaries =
                schoolVoting.legacyVoting(council)
                        ? schoolVoting.summaries(
                                council,
                                page.getContent().stream()
                                        .map(CouncilInnovation::getInnovation)
                                        .toList(),
                                viewer)
                        : java.util.Map
                                .<String, fit.iuh.innovation.dto.response.council.SchoolVoteSummary>
                                        of();
        Map<String, List<ReviewScore>> scoresByInnovation =
                reviewScoreRepository.findByCouncilMember_Council_Id(councilId).stream()
                        .filter(s -> s.getInnovation() != null && s.getActualScore() != null)
                        .collect(Collectors.groupingBy(s -> s.getInnovation().getId()));

        List<CouncilInnovationResponse> responses =
                page.getContent().stream()
                        .map(
                                ci -> {
                                    CouncilInnovationResponse resp =
                                            councilMapper.toCouncilInnovationResponse(ci);
                                    if (schoolSummaries.containsKey(resp.innovationId()))
                                        return new CouncilInnovationResponse(
                                                        resp.id(),
                                                        resp.innovationId(),
                                                        resp.innovationName(),
                                                        resp.status(),
                                                        resp.authorName(),
                                                        resp.departmentName(),
                                                        resp.assignedAt(),
                                                        resp.assignedBy(),
                                                        null,
                                                        null,
                                                        null,
                                                        null,
                                                        null,
                                                        resp.isScore(),
                                                        resp.coAuthorCount(),
                                                        null,
                                                        null,
                                                        null,
                                                        null,
                                                        CouncilScoringRules.isAuthor(
                                                                ci.getInnovation(), viewer),
                                                        (int)
                                                                council.getCouncilMembers().stream()
                                                                        .filter(
                                                                                m ->
                                                                                        CouncilScoringRules
                                                                                                .isAuthor(
                                                                                                        ci
                                                                                                                .getInnovation(),
                                                                                                        m
                                                                                                                .getUser()))
                                                                        .count())
                                                .withSchoolVote(
                                                        schoolSummaries.get(resp.innovationId()));
                                    List<ReviewScore> scores =
                                            CouncilScoringRules.eligibleScores(
                                                    council,
                                                    ci.getInnovation(),
                                                    scoresByInnovation.getOrDefault(
                                                            resp.innovationId(), List.of()));
                                    boolean eligibleViewer =
                                            ci.getInnovation().isScore()
                                                    && council.getCouncilMembers().stream()
                                                            .anyMatch(
                                                                    m ->
                                                                            m.getUser() != null
                                                                                    && Objects
                                                                                            .equals(
                                                                                                    m.getUser()
                                                                                                            .getId(),
                                                                                                    viewer
                                                                                                            .getId()));
                                    ReviewScore ownScore =
                                            scores.stream()
                                                    .filter(
                                                            sc ->
                                                                    Objects.equals(
                                                                            sc.getCouncilMember()
                                                                                    .getUser()
                                                                                    .getId(),
                                                                            viewer.getId()))
                                                    .findFirst()
                                                    .orElse(null);
                                    String ownScoreId = ownScore == null ? null : ownScore.getId();
                                    boolean rescore =
                                            ownScore != null
                                                    && ownScore.getDeviationStatus()
                                                            == ReviewScore.DeviationStatus
                                                                    .RESCORE_REQUESTED;
                                    double avgScore =
                                            scores.isEmpty()
                                                    ? 0.0
                                                    : scores.stream()
                                                            .mapToInt(ReviewScore::getActualScore)
                                                            .average()
                                                            .orElse(0.0);
                                    return new CouncilInnovationResponse(
                                            resp.id(),
                                            resp.innovationId(),
                                            resp.innovationName(),
                                            resp.status(),
                                            resp.authorName(),
                                            resp.departmentName(),
                                            resp.assignedAt(),
                                            resp.assignedBy(),
                                            avgScore,
                                            (long) scores.size(),
                                            CouncilScoringRules.eligibleMembers(
                                                            council, ci.getInnovation())
                                                    .size(),
                                            eligibleViewer,
                                            ownScoreId,
                                            resp.isScore(),
                                            resp.coAuthorCount(),
                                            null,
                                            (int)
                                                    scores.stream()
                                                            .filter(
                                                                    sc ->
                                                                            sc.getDeviationStatus()
                                                                                            != null
                                                                                    && sc.getDeviationStatus()
                                                                                            .pending())
                                                            .count(),
                                            ownScore == null
                                                            || ownScore.getDeviationStatus() == null
                                                    ? null
                                                    : ownScore.getDeviationStatus().name(),
                                            rescore ? ownScore.getDeviationReason() : null,
                                            CouncilScoringRules.isAuthor(
                                                    ci.getInnovation(), viewer),
                                            (int)
                                                    council.getCouncilMembers().stream()
                                                            .filter(
                                                                    m ->
                                                                            CouncilScoringRules
                                                                                    .isAuthor(
                                                                                            ci
                                                                                                    .getInnovation(),
                                                                                            m
                                                                                                    .getUser()))
                                                            .count(),
                                            CouncilScoringRules.authorUserIds(ci.getInnovation()));
                                })
                        .toList();

        return PageResponse.<CouncilInnovationResponse>builder()
                .content(responses)
                .pageNumber(page.getNumber())
                .pageSize(page.getSize())
                .totalElements(page.getTotalElements())
                .totalPages(page.getTotalPages())
                .hasNext(page.hasNext())
                .hasPrevious(page.hasPrevious())
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public fit.iuh.innovation.dto.response.council.CouncilResultsSummary resultsSummary(
            String level, String roundId, String departmentId, String keyword, String result) {
        ReviewCouncilLevelEnum lv =
                "TRUONG".equalsIgnoreCase(level)
                        ? ReviewCouncilLevelEnum.TRUONG
                        : ReviewCouncilLevelEnum.KHOA;
        User viewer = getCurrentUser();
        // quản trị khoa (không phải quản trị toàn trường) chỉ xem khoa mình
        String scopeDepartment =
                !isGlobalUser(viewer) && viewer.getDepartment() != null
                        ? viewer.getDepartment().getId()
                        : StringUtils.hasText(departmentId) ? departmentId : null;
        List<Council> closed =
                (StringUtils.hasText(roundId)
                                ? councilRepository.findByInnovationRound_Id(roundId)
                                : councilRepository.findAll())
                        .stream()
                                .filter(
                                        c ->
                                                c.getReviewCouncilLevelEnum() == lv
                                                        && c.getStatus() == CouncilStatus.COMPLETED)
                                .filter(
                                        c ->
                                                lv == ReviewCouncilLevelEnum.TRUONG
                                                        || scopeDepartment == null
                                                        || c.getDepartment() != null
                                                                && scopeDepartment.equals(
                                                                        c.getDepartment().getId()))
                                .toList();
        List<fit.iuh.innovation.dto.response.council.CouncilResultsSummary.CouncilRow> rows =
                new ArrayList<>();
        List<fit.iuh.innovation.dto.response.council.CouncilResultsSummary.Item> items =
                new ArrayList<>();
        for (Council council : closed) {
            Map<String, List<ReviewScore>> byIdea =
                    reviewScoreRepository.findByCouncilMember_Council_Id(council.getId()).stream()
                            .filter(s -> s.getInnovation() != null && s.getActualScore() != null)
                            .collect(Collectors.groupingBy(s -> s.getInnovation().getId()));
            int passed = 0, failed = 0;
            List<Double> averages = new ArrayList<>();
            List<CouncilInnovation> links =
                    councilInnovationRepository.findByCouncil_Id(council.getId());
            for (CouncilInnovation ci : links) {
                Innovation idea = ci.getInnovation();
                // Trường: chỉ tính bài thuộc khoa đang lọc (nếu có)
                if (lv == ReviewCouncilLevelEnum.TRUONG
                        && scopeDepartment != null
                        && (idea.getUser() == null
                                || idea.getUser().getDepartment() == null
                                || !scopeDepartment.equals(idea.getUser().getDepartment().getId())))
                    continue;
                List<ReviewScore> scores =
                        CouncilScoringRules.eligibleScores(
                                council, idea, byIdea.getOrDefault(idea.getId(), List.of()));
                Double avg =
                        !idea.isScore() || scores.isEmpty()
                                ? null
                                : Math.round(
                                                scores.stream()
                                                                .mapToInt(
                                                                        ReviewScore::getActualScore)
                                                                .average()
                                                                .orElse(0)
                                                        * 10)
                                        / 10.0;
                Boolean ok = !idea.isScore() ? null : passedAt(lv, idea.getStatus());
                if (Boolean.TRUE.equals(ok)) passed++;
                else if (Boolean.FALSE.equals(ok)) failed++;
                if (avg != null) averages.add(avg);
                items.add(
                        new fit.iuh.innovation.dto.response.council.CouncilResultsSummary.Item(
                                idea.getId(),
                                idea.getInnovationName(),
                                idea.getUser() == null ? null : idea.getUser().getFullName(),
                                idea.getUser() == null || idea.getUser().getDepartment() == null
                                        ? null
                                        : idea.getUser().getDepartment().getDepartmentName(),
                                council.getId(),
                                council.getName(),
                                avg,
                                scores.size(),
                                idea.getStatus() == null ? null : idea.getStatus().name(),
                                ok));
            }
            rows.add(
                    new fit.iuh.innovation.dto.response.council.CouncilResultsSummary.CouncilRow(
                            council.getId(),
                            council.getName(),
                            council.getDepartment() == null
                                    ? null
                                    : council.getDepartment().getDepartmentName(),
                            links.size(),
                            passed,
                            failed,
                            averages.isEmpty()
                                    ? null
                                    : Math.round(
                                                    averages.stream()
                                                                    .mapToDouble(
                                                                            Double::doubleValue)
                                                                    .average()
                                                                    .orElse(0)
                                                            * 10)
                                            / 10.0));
        }
        // số liệu tính trên toàn bộ; bảng xếp hạng lọc theo từ khoá (tên / tác giả) và kết quả
        String kw = keyword == null ? "" : keyword.trim().toLowerCase(java.util.Locale.ROOT);
        items.removeIf(
                i ->
                        !kw.isEmpty()
                                && !(Objects.toString(i.innovationName(), "")
                                                + " "
                                                + Objects.toString(i.authorName(), ""))
                                        .toLowerCase(java.util.Locale.ROOT)
                                        .contains(kw));
        if ("PASSED".equalsIgnoreCase(result))
            items.removeIf(i -> !Boolean.TRUE.equals(i.passed()));
        if ("FAILED".equalsIgnoreCase(result))
            items.removeIf(i -> !Boolean.FALSE.equals(i.passed()));
        // điểm cao xếp trước; bài chỉ theo dõi (không điểm) xuống cuối
        items.sort(
                Comparator.comparing(
                        fit.iuh.innovation.dto.response.council.CouncilResultsSummary.Item
                                ::averageScore,
                        Comparator.nullsLast(Comparator.reverseOrder())));
        return new fit.iuh.innovation.dto.response.council.CouncilResultsSummary(rows, items);
    }

    /**
     * Đạt ở cấp {@code level} hay không, suy từ trạng thái hiện tại của sáng kiến; null = chưa có
     * kết quả.
     */
    private static Boolean passedAt(ReviewCouncilLevelEnum level, InnovationStatus status) {
        if (status == null) return null;
        if (level == ReviewCouncilLevelEnum.KHOA)
            return switch (status) {
                case KHOA_APPROVED,
                        PENDING_TRUONG_REVIEW,
                        TRUONG_APPROVED,
                        TRUONG_REJECTED,
                        FINAL_APPROVED ->
                        true;
                case KHOA_REJECTED -> false;
                default -> null;
            };
        return switch (status) {
            case TRUONG_APPROVED, FINAL_APPROVED -> true;
            case TRUONG_REJECTED -> false;
            default -> null;
        };
    }

    @Override
    @Transactional(readOnly = true)
    public List<CouncilResultResponse> getCouncilResults(String councilId) {
        Council council =
                councilRepository
                        .findById(councilId)
                        .orElseThrow(() -> new AppException(ErrorCode.COUNCIL_NOT_EXISTED));
        assertCanView(council);

        // Chỉ tính điểm của những sáng kiến thực sự được phân công vào hội đồng này
        Set<String> assignedInnovationIds =
                councilInnovationRepository.findByCouncil_Id(councilId).stream()
                        .map(ci -> ci.getInnovation().getId())
                        .collect(Collectors.toSet());

        List<ReviewScore> scores =
                reviewScoreRepository.findByCouncilMember_Council_Id(councilId).stream()
                        .filter(
                                s ->
                                        s.getInnovation() != null
                                                && assignedInnovationIds.contains(
                                                        s.getInnovation().getId()))
                        .filter(s -> s.getInnovation().isScore())
                        .filter(
                                s ->
                                        CouncilScoringRules.eligibleScores(
                                                                council,
                                                                s.getInnovation(),
                                                                List.of(s))
                                                        .size()
                                                == 1)
                        .toList();

        Map<String, List<ReviewScore>> groupedByInnovation =
                scores.stream()
                        .collect(Collectors.groupingBy(score -> score.getInnovation().getId()));

        return groupedByInnovation.entrySet().stream()
                .map(
                        entry -> {
                            List<ReviewScore> innovationScores = entry.getValue();
                            Innovation innovation = innovationScores.getFirst().getInnovation();
                            int totalScore =
                                    innovationScores.stream()
                                            .map(ReviewScore::getActualScore)
                                            .filter(Objects::nonNull)
                                            .mapToInt(Integer::intValue)
                                            .sum();
                            long count =
                                    innovationScores.stream()
                                            .filter(s -> s.getActualScore() != null)
                                            .count();
                            double average = count == 0 ? 0D : (double) totalScore / count;
                            return new CouncilResultResponse(
                                    innovation.getId(),
                                    innovation.getInnovationName(),
                                    average,
                                    count,
                                    totalScore);
                        })
                .sorted(
                        Comparator.comparing(
                                CouncilResultResponse::innovationName,
                                Comparator.nullsLast(String::compareToIgnoreCase)))
                .toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(
            value = {"councils", "innovations", "innovation"},
            allEntries = true)
    public CouncilScoreResponse scoreInnovation(
            String councilId, String innovationId, CouncilScoreRequest request) {
        Council council =
                councilRepository
                        .findById(councilId)
                        .orElseThrow(() -> new AppException(ErrorCode.COUNCIL_NOT_EXISTED));

        if (council.getStatus() == CouncilStatus.COMPLETED
                || council.getStatus() == CouncilStatus.CANCELLED) {
            throw new AppException(ErrorCode.COUNCIL_COMPLETED_CANNOT_MODIFY);
        }

        if (schoolVoting.legacyVoting(council))
            throw new AppException(
                    ErrorCode.INVALID_INNOVATION_STATUS,
                    "Hội đồng Trường này dùng phiếu đồng ý/không đồng ý (đã có phiếu trước khi chuyển sang chấm điểm).");

        Innovation innovation =
                innovationRepository
                        .findById(innovationId)
                        .orElseThrow(() -> new AppException(ErrorCode.INNOVATION_NOT_EXISTED));

        if (!councilInnovationRepository.existsByCouncil_IdAndInnovation_Id(
                councilId, innovationId)) {
            throw new AppException(ErrorCode.INNOVATION_NOT_ASSIGNED_TO_COUNCIL);
        }

        User currentUser = getCurrentUser();
        CouncilMember councilMember =
                councilMemberRepository
                        .findByCouncil_IdAndUser_Id(councilId, currentUser.getId())
                        .orElseThrow(() -> new AppException(ErrorCode.COUNCIL_MEMBER_NOT_EXISTED));

        requireScoredInnovation(innovation);
        if (innovation.getStatus() != null
                && innovation.getStatus()
                        != CouncilScoringRules.pendingStatus(council.getReviewCouncilLevelEnum()))
            throw new AppException(
                    ErrorCode.INNOVATION_ALREADY_DECIDED,
                    "Sáng kiến đã được chốt kết quả, không chấm được nữa.");

        if (reviewScoreRepository.existsByCouncilMember_IdAndInnovation_Id(
                councilMember.getId(), innovationId)) {
            throw new AppException(ErrorCode.INNOVATION_ALREADY_SCORING);
        }

        InnovationSchedule.requireScoring(
                council.getInnovationRound(),
                council.getReviewCouncilLevelEnum(),
                departmentOf(council),
                InnovationSchedule.today());
        CouncilSchedule.requireWorkingDay(council, InnovationSchedule.today());

        int total = CouncilScoringRules.total(council.getInnovationRound(), request.content());
        CouncilScoringRules.applyEvaluation(council.getInnovationRound(), request.content(), total);

        ReviewScore reviewScore =
                ReviewScore.builder()
                        .content(request.content())
                        .actualScore(total)
                        .scoreLevel(
                                total
                                                >= CouncilScoringRules.passingScore(
                                                        council.getInnovationRound())
                                        ? "DAT"
                                        : "KHONG_DAT")
                        .innovation(innovation)
                        .councilMember(councilMember)
                        .createdAt(new Date())
                        .updatedAt(new Date())
                        .createdBy(currentUser.getPersonalId())
                        .updatedBy(currentUser.getPersonalId())
                        .build();

        ReviewScore saved = reviewScoreRepository.save(reviewScore);
        reviewScoreRepository.flush();
        reviewDeviations(council, innovation, saved.getId());
        approveIfAllScored(council, innovation);
        return toScoreResponse(saved);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(
            value = {"councils", "innovations", "innovation"},
            allEntries = true)
    public CouncilResponse completeCouncil(String councilId) {
        Council council =
                councilRepository
                        .findDetailById(councilId)
                        .orElseThrow(() -> new AppException(ErrorCode.COUNCIL_NOT_EXISTED));
        assertCanManage(council);
        if (council.getReviewCouncilLevelEnum() == ReviewCouncilLevelEnum.KHOA)
            innovationRoundRepository.findForCouncilCreation(council.getInnovationRound().getId());
        boolean legacy = schoolVoting.legacyVoting(council);
        if (council.getReviewCouncilLevelEnum() == ReviewCouncilLevelEnum.TRUONG
                // chỉ bài đã vào quy trình hội đồng mới chặn đóng hội đồng; bài chưa từng
                // được phân công (vd. khoa không lập hội đồng) vẫn ở trạng thái Đã nộp
                // và không được khoá hội đồng Trường mãi
                && innovationRepository.existsByInnovationRound_IdAndIsScoreTrueAndStatusIn(
                        council.getInnovationRound().getId(),
                        legacy
                                ? List.of(
                                        InnovationStatus.PENDING_KHOA_REVIEW,
                                        InnovationStatus.KHOA_APPROVED,
                                        InnovationStatus.PENDING_TRUONG_REVIEW)
                                // nhiều hội đồng Trường: bài chờ ở hội đồng khác không chặn;
                                // chỉ chặn khi Khoa còn có thể chuyển bài lên
                                : List.of(
                                        InnovationStatus.PENDING_KHOA_REVIEW,
                                        InnovationStatus.KHOA_APPROVED)))
            throw new AppException(
                    ErrorCode.COUNCIL_INNOVATION_NOT_ALL_SCORED,
                    "Đợt còn hồ sơ chờ Khoa hoặc Trường xử lý.");

        if (council.getStatus() == CouncilStatus.CANCELLED) {
            throw new AppException(ErrorCode.COUNCIL_STATUS_INVALID);
        }
        if (council.getStatus() == CouncilStatus.COMPLETED) {
            throw new AppException(ErrorCode.COUNCIL_STATUS_TRANSITION_INVALID);
        }

        List<CouncilInnovation> assignments =
                councilInnovationRepository.findByCouncil_Id(councilId);
        if (assignments.isEmpty()) {
            throw new AppException(ErrorCode.COUNCIL_HAS_NO_INNOVATION);
        }
        if (!legacy) requireNoPendingDeviation(council, assignments);

        for (CouncilInnovation ci : assignments) {
            if (council.getReviewCouncilLevelEnum() == ReviewCouncilLevelEnum.TRUONG && !legacy) {
                if (ci.getInnovation().isScore()
                        && ci.getInnovation().getStatus() == InnovationStatus.PENDING_TRUONG_REVIEW)
                    concludeInnovation(council, ci.getInnovation());
            } else if (council.getReviewCouncilLevelEnum() == ReviewCouncilLevelEnum.TRUONG) {
                if (!Set.of(
                                InnovationStatus.TRUONG_APPROVED,
                                InnovationStatus.FINAL_APPROVED,
                                InnovationStatus.TRUONG_REJECTED)
                        .contains(ci.getInnovation().getStatus()))
                    throw new AppException(
                            ErrorCode.COUNCIL_INNOVATION_NOT_ALL_SCORED,
                            "Còn sáng kiến chưa chốt biểu quyết.");
            } else if (ci.getInnovation().isScore()
                    && ci.getInnovation().getStatus() == InnovationStatus.PENDING_KHOA_REVIEW)
                concludeInnovation(council, ci.getInnovation());
        }

        council.setStatus(CouncilStatus.COMPLETED);
        Council saved = councilRepository.save(council);
        if (council.getReviewCouncilLevelEnum() == ReviewCouncilLevelEnum.KHOA)
            forwardToSchool(council.getInnovationRound().getId());
        return councilMapper.toCouncilResponse(saved);
    }

    /**
     * Đóng hội đồng bằng tay: phiếu lệch của bài chưa chốt phải được yêu cầu chấm lại hoặc chấp
     * nhận trước (tới hạn thì hệ thống tự chốt).
     */
    private void requireNoPendingDeviation(Council council, List<CouncilInnovation> assignments) {
        InnovationStatus pending =
                CouncilScoringRules.pendingStatus(council.getReviewCouncilLevelEnum());
        long open =
                assignments.stream()
                        .map(CouncilInnovation::getInnovation)
                        .filter(i -> i.isScore() && i.getStatus() == pending)
                        .flatMap(
                                i ->
                                        reviewScoreRepository
                                                .findByCouncilMember_Council_IdAndInnovation_Id(
                                                        council.getId(), i.getId())
                                                .stream())
                        .filter(
                                sc ->
                                        sc.getDeviationStatus() != null
                                                && sc.getDeviationStatus().pending())
                        .count();
        if (open > 0)
            throw new AppException(
                    ErrorCode.INVALID_REQUEST,
                    "Còn "
                            + open
                            + " phiếu lệch chưa xử lý — yêu cầu chấm lại hoặc chấp nhận trước khi đóng hội đồng.");
    }

    /**
     * Chia đều các sáng kiến vừa đạt cấp Khoa của đợt vào các hội đồng Trường (khóa các hội đồng
     * Trường trước để hai lần chuyển đồng thời không gán trùng). Đợt chưa có hội đồng Trường thì
     * bài chờ.
     */
    private void forwardToSchool(String roundId) {
        List<Council> schools =
                councilRepository.findByInnovationRound_Id(roundId).stream()
                        .filter(c -> c.getReviewCouncilLevelEnum() == ReviewCouncilLevelEnum.TRUONG)
                        .toList();
        if (schools.isEmpty()) return;
        for (Council school : schools)
            entityManager.refresh(school, jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
        // nhiều hội đồng Trường: chia đều bài vừa đạt cấp Khoa
        // (ít tải nhất, tránh tác giả, ưu tiên tránh cùng khoa)
        distribution.distribute(
                roundId, ReviewCouncilLevelEnum.TRUONG, null, false, actorOrSystem());
    }

    /** Mã người đang đăng nhập, hoặc {@code "SYSTEM"} khi chạy từ tác vụ định kỳ. */
    private static String actorOrSystem() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        return auth == null || auth.getName() == null || "anonymousUser".equals(auth.getName())
                ? "SYSTEM"
                : auth.getName();
    }

    /**
     * Quy tắc 1: mọi thành viên đã chấm và trung bình đạt (không còn phiếu lệch chờ xử lý) thì
     * duyệt ngay. Cấp Khoa: chuyển luôn bài sang hội đồng Trường.
     */
    private void approveIfAllScored(Council council, Innovation innovation) {
        if (schoolVoting.legacyVoting(council) || !allScoredAndPassing(council, innovation)) return;
        if (council.getReviewCouncilLevelEnum() == ReviewCouncilLevelEnum.TRUONG) {
            innovation.setStatus(InnovationStatus.TRUONG_APPROVED);
            innovationRepository.save(innovation);
            return;
        }
        innovation.setStatus(InnovationStatus.KHOA_APPROVED);
        innovationRepository.save(innovation);
        forwardToSchool(council.getInnovationRound().getId());
    }

    /**
     * Đủ phiếu, không còn phiếu lệch chờ xử lý và trung bình ≥ điểm đạt. Dưới điểm đạt thì bài vẫn
     * chờ tới hạn chấm (thành viên còn sửa phiếu được).
     */
    private boolean allScoredAndPassing(Council council, Innovation innovation) {
        if (!innovation.isScore()
                || innovation.getStatus()
                        != CouncilScoringRules.pendingStatus(council.getReviewCouncilLevelEnum()))
            return false;
        var all =
                reviewScoreRepository.findByCouncilMember_Council_IdAndInnovation_Id(
                        council.getId(), innovation.getId());
        try {
            CouncilScoringRules.requireComplete(council, innovation, all);
        } catch (AppException notYet) {
            return false;
        }
        // phiếu lệch chưa được người quản lý hội đồng xử lý: chưa duyệt sớm
        if (CouncilScoringRules.eligibleScores(council, innovation, all).stream()
                .anyMatch(s -> s.getDeviationStatus() != null && s.getDeviationStatus().pending()))
            return false;
        return CouncilScoringRules.passes(
                council.getInnovationRound(),
                CouncilScoringRules.eligibleScores(council, innovation, all));
    }

    /**
     * Hết thời gian chấm/biểu quyết cấp Trường của đợt: chốt và đóng các hội đồng Trường (hội đồng
     * biểu quyết cũ chốt theo đa số phiếu, hội đồng chấm điểm theo Quy tắc 2).
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(
            value = {"councils", "innovations", "innovation"},
            allEntries = true)
    public int settleSchoolCouncils(String roundId) {
        int settled = 0;
        for (Council council : councilRepository.findByInnovationRound_Id(roundId)) {
            if (council.getReviewCouncilLevelEnum() != ReviewCouncilLevelEnum.TRUONG) continue;
            if (schoolVoting.legacyVoting(council)) {
                settled += schoolVoting.settle(council);
                continue;
            }
            settled += settleByScores(council, true);
        }
        return settled;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(
            value = {"councils", "innovations", "innovation"},
            allEntries = true)
    /**
     * Tác vụ định kỳ: duyệt sớm theo Quy tắc 1 và chốt theo Quy tắc 2 các hội đồng Khoa (rồi hội
     * đồng Trường chấm điểm) của đợt đang hoạt động; bài đạt cấp Khoa được chuyển lên Trường.
     */
    public int concludeExpiredKhoaCouncils(java.time.LocalDate today) {
        int settled = 0;
        Set<String> rounds = new HashSet<>();
        for (Council council :
                councilRepository.findByReviewCouncilLevelEnum(ReviewCouncilLevelEnum.KHOA)) {
            InnovationRound round = council.getInnovationRound();
            if (round == null
                    || round.getInnovationRoundStatus() != InnovationRoundStatus.ACTIVE
                    || council.getStatus() == CouncilStatus.COMPLETED
                    || council.getStatus() == CouncilStatus.CANCELLED) continue;
            int done = settleCouncil(council, timeOver(council, today));
            if (done > 0 || council.getStatus() == CouncilStatus.COMPLETED)
                rounds.add(round.getId());
            settled += done;
        }
        rounds.forEach(this::forwardToSchool);
        // Hội đồng Trường chấm điểm (không phải hội đồng bỏ phiếu cũ):
        // cùng quy tắc khi hết hạn chấm cấp Trường
        for (Council council :
                councilRepository.findByReviewCouncilLevelEnum(ReviewCouncilLevelEnum.TRUONG)) {
            InnovationRound round = council.getInnovationRound();
            if (round == null
                    || round.getInnovationRoundStatus() != InnovationRoundStatus.ACTIVE
                    || council.getStatus() == CouncilStatus.COMPLETED
                    || council.getStatus() == CouncilStatus.CANCELLED
                    || schoolVoting.legacyVoting(council)) continue;
            settled += settleCouncil(council, timeOver(council, today));
        }
        return settled;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(
            value = {"councils", "innovations", "innovation"},
            allEntries = true)
    public int placeWaitingInnovations(java.time.LocalDate today) {
        int placed = 0;
        Set<String> seen = new HashSet<>();
        for (Council council :
                councilRepository.findByReviewCouncilLevelEnum(ReviewCouncilLevelEnum.KHOA)) {
            InnovationRound round = council.getInnovationRound();
            if (round == null
                    || round.getInnovationRoundStatus() != InnovationRoundStatus.ACTIVE
                    || (council.getStatus() != CouncilStatus.NEW
                            && council.getStatus() != CouncilStatus.IN_PROGRESS)) continue;
            String dept = departmentOf(council);
            if (!seen.add(round.getId() + ":" + dept)
                    || !InnovationSchedule.canScore(
                            round, ReviewCouncilLevelEnum.KHOA, dept, today)) continue;
            placed +=
                    distribution
                            .distribute(
                                    round.getId(),
                                    ReviewCouncilLevelEnum.KHOA,
                                    dept,
                                    false,
                                    "SYSTEM",
                                    true)
                            .assigned();
        }
        return placed;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(
            value = {"councils", "innovations", "innovation"},
            allEntries = true)
    public int concludeFacultyCouncils(String roundId, String departmentId) {
        int settled = 0;
        for (Council council : councilRepository.findByInnovationRound_Id(roundId)) {
            if (council.getReviewCouncilLevelEnum() != ReviewCouncilLevelEnum.KHOA
                    || !Objects.equals(departmentOf(council), departmentId)
                    || council.getStatus() == CouncilStatus.COMPLETED
                    || council.getStatus() == CouncilStatus.CANCELLED) continue;
            settled += settleCouncil(council, true);
        }
        forwardToSchool(roundId);
        return settled;
    }

    /** Chốt hội đồng chấm điểm theo phiếu đã có (hết thời gian), rồi đóng hội đồng. */
    private int settleByScores(Council council, boolean over) {
        if (council.getStatus() == CouncilStatus.COMPLETED
                || council.getStatus() == CouncilStatus.CANCELLED) return 0;
        return settleCouncil(council, over);
    }

    /**
     * Rule 1 (đủ phiếu, đạt, không còn phiếu lệch chờ xử lý → duyệt ngay) và Rule 2 (hết thời gian
     * → chốt theo phiếu đã có: trung bình ≥ ngưỡng đạt là đạt, còn lại không đạt; phiếu lệch chưa
     * xử lý được ghi "quá hạn chưa xử lý").
     */
    private int settleCouncil(Council council, boolean over) {
        InnovationRound round = council.getInnovationRound();
        boolean school = council.getReviewCouncilLevelEnum() == ReviewCouncilLevelEnum.TRUONG;
        InnovationStatus pending =
                CouncilScoringRules.pendingStatus(council.getReviewCouncilLevelEnum());
        int settled = 0;
        for (CouncilInnovation ci : councilInnovationRepository.findByCouncil_Id(council.getId())) {
            Innovation innovation = ci.getInnovation();
            if (!innovation.isScore() || innovation.getStatus() != pending) continue;
            if (over) {
                var all =
                        reviewScoreRepository.findByCouncilMember_Council_IdAndInnovation_Id(
                                council.getId(), innovation.getId());
                expirePendingDeviations(all);
                // chấm đủ mới thông qua: thiếu phiếu của thành viên hợp lệ nào thì không đạt,
                // dù trung bình các phiếu đã có ≥ ngưỡng
                boolean passed =
                        complete(council, innovation, all)
                                && CouncilScoringRules.passes(
                                        round,
                                        CouncilScoringRules.eligibleScores(
                                                council, innovation, all));
                innovation.setStatus(
                        school
                                ? (passed
                                        ? InnovationStatus.TRUONG_APPROVED
                                        : InnovationStatus.TRUONG_REJECTED)
                                : (passed
                                        ? InnovationStatus.KHOA_APPROVED
                                        : InnovationStatus.KHOA_REJECTED));
            } else if (allScoredAndPassing(council, innovation)) {
                // Quy tắc 1 cho phiếu đã lưu trước khi có quy tắc này
                innovation.setStatus(
                        school ? InnovationStatus.TRUONG_APPROVED : InnovationStatus.KHOA_APPROVED);
            } else continue;
            innovation.setUpdateBy("SYSTEM");
            innovationRepository.save(innovation);
            settled++;
        }
        if (over) {
            council.setStatus(CouncilStatus.COMPLETED);
            councilRepository.save(council);
        }
        return settled;
    }

    /**
     * Hết hạn chấm: phiếu lệch còn chờ xử lý chuyển sang "Quá hạn chưa xử lý" (chốt theo điểm hiện
     * có).
     */
    private void expirePendingDeviations(List<ReviewScore> scores) {
        for (ReviewScore score : scores) {
            if (score.getDeviationStatus() == null || !score.getDeviationStatus().pending())
                continue;
            score.setDeviationStatus(ReviewScore.DeviationStatus.EXPIRED);
            score.setDeviationReason("Quá hạn chưa xử lý — đã chốt theo điểm hiện có.");
            score.setDeviationResolvedBy("SYSTEM");
            score.setDeviationResolvedAt(new Date());
            reviewScoreRepository.save(score);
        }
    }

    /** Đã quá hạn chấm của hội đồng (xem {@link #deadline}). */
    private static boolean timeOver(Council council, java.time.LocalDate today) {
        return deadline(council).map(today::isAfter).orElse(false);
    }

    /** Id khoa của hội đồng (null với hội đồng cấp Trường). */
    static String departmentOf(Council council) {
        return council == null || council.getDepartment() == null
                ? null
                : council.getDepartment().getId();
    }

    /**
     * Hạn chấm của hội đồng: ngày sớm hơn giữa ngày kết thúc hội đồng và ngày kết thúc giai đoạn
     * chấm cùng cấp của đợt (hội đồng Khoa của khoa có lịch riêng: cửa sổ Chấm của khoa). Rỗng nếu
     * không xác định được.
     */
    private static Optional<java.time.LocalDate> deadline(Council council) {
        Optional<java.time.LocalDate> own =
                Optional.ofNullable(council.getEndDate()).map(InnovationSchedule::day);
        // hội đồng Khoa của khoa có lịch riêng: hạn chót là ngày cuối giai đoạn Chấm của khoa
        var faculty =
                council.getReviewCouncilLevelEnum() == ReviewCouncilLevelEnum.KHOA
                                && council.getInnovationRound() != null
                        ? council.getInnovationRound().scheduleOf(departmentOf(council))
                        : null;
        if (faculty != null)
            return Optional.of(
                    own.isPresent() && own.get().isBefore(faculty.getScoringEnd())
                            ? own.get()
                            : faculty.getScoringEnd());
        var phases =
                council.getInnovationRound() == null
                        ? null
                        : council.getInnovationRound().getInnovationPhases();
        Optional<java.time.LocalDate> phase =
                phases == null
                        ? Optional.empty()
                        : phases.stream()
                                .filter(
                                        ph ->
                                                ph.getPhaseType() == PhaseTypeEnum.SCORING
                                                        && ph.getReviewCouncilLevel()
                                                                == council
                                                                        .getReviewCouncilLevelEnum()
                                                        && ph.getEndDate() != null)
                                .map(ph -> InnovationSchedule.day(ph.getEndDate()))
                                .max(Comparator.naturalOrder());
        if (own.isEmpty()) return phase;
        if (phase.isEmpty()) return own;
        return Optional.of(own.get().isBefore(phase.get()) ? own.get() : phase.get());
    }

    /**
     * Mọi thành viên đủ điều kiện đã chấm (không ném lỗi như {@link
     * CouncilScoringRules#requireComplete}).
     */
    private static boolean complete(
            Council council, Innovation innovation, List<ReviewScore> scores) {
        try {
            CouncilScoringRules.requireComplete(council, innovation, scores);
            return true;
        } catch (AppException notYet) {
            return false;
        }
    }

    /**
     * Nhắc chấm: còn ≤ 2 ngày tới hạn mà thành viên hợp lệ chưa chấm bài nào thì báo người đó, kèm
     * một thông báo tổng cho người tạo hội đồng (tới hạn, bài thiếu phiếu sẽ không đạt). Mỗi người
     * chỉ nhận một lần cho mỗi hạn (dedupKey).
     */
    @Override
    @Transactional(readOnly = true)
    public int remindMissingScores(java.time.LocalDate today) {
        int sent = 0;
        for (ReviewCouncilLevelEnum level : ReviewCouncilLevelEnum.values()) {
            for (Council council : councilRepository.findByReviewCouncilLevelEnum(level)) {
                InnovationRound round = council.getInnovationRound();
                if (round == null
                        || round.getInnovationRoundStatus() != InnovationRoundStatus.ACTIVE
                        || (council.getStatus() != CouncilStatus.NEW
                                && council.getStatus() != CouncilStatus.IN_PROGRESS)
                        || schoolVoting.legacyVoting(council)) continue;
                var due = deadline(council).orElse(null);
                if (due == null) continue;
                long daysLeft = java.time.temporal.ChronoUnit.DAYS.between(today, due);
                if (daysLeft < 0 || daysLeft > 2) continue;
                InnovationStatus pending = CouncilScoringRules.pendingStatus(level);
                Map<String, Integer> missing =
                        new LinkedHashMap<>(); // userId → số bài còn thiếu phiếu
                Map<String, Integer> rescore =
                        new LinkedHashMap<>(); // userId → số bài được yêu cầu chấm lại
                int flagged =
                        0; // phiếu lệch chờ người quản lý xử lý (đánh dấu lệch + đang chờ chấm lại)
                for (CouncilInnovation ci :
                        councilInnovationRepository.findByCouncil_Id(council.getId())) {
                    Innovation idea = ci.getInnovation();
                    if (!idea.isScore() || idea.getStatus() != pending) continue;
                    var scores =
                            reviewScoreRepository.findByCouncilMember_Council_IdAndInnovation_Id(
                                    council.getId(), idea.getId());
                    Set<String> scored =
                            CouncilScoringRules.eligibleScores(council, idea, scores).stream()
                                    .map(sc -> sc.getCouncilMember().getId())
                                    .collect(Collectors.toSet());
                    Set<String> eligible = CouncilScoringRules.eligibleMembers(council, idea);
                    council.getCouncilMembers().stream()
                            .filter(
                                    m ->
                                            eligible.contains(m.getId())
                                                    && !scored.contains(m.getId()))
                            .forEach(m -> missing.merge(m.getUser().getId(), 1, Integer::sum));
                    for (ReviewScore sc :
                            CouncilScoringRules.eligibleScores(council, idea, scores)) {
                        if (sc.getDeviationStatus() == null || !sc.getDeviationStatus().pending())
                            continue;
                        flagged++;
                        if (sc.getDeviationStatus()
                                == ReviewScore.DeviationStatus.RESCORE_REQUESTED)
                            rescore.merge(sc.getCouncilMember().getUser().getId(), 1, Integer::sum);
                    }
                }
                if (missing.isEmpty() && flagged == 0) continue;
                String day = due.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM"));
                String link = "/councils/" + council.getId();
                List<fit.iuh.notification.service.NotificationService.Message> messages =
                        new ArrayList<>();
                // phiếu lệch chưa xử lý: quá hạn hệ thống chốt theo điểm hiện có,
                // nên nhắc người chấm lại và người tạo hội đồng
                rescore.forEach(
                        (userId, n) ->
                                messages.add(
                                        new fit.iuh.notification.service.NotificationService
                                                .Message(
                                                userId,
                                                "Sắp hết hạn chấm lại sáng kiến",
                                                "Bạn được yêu cầu chấm lại "
                                                        + n
                                                        + " sáng kiến, hạn "
                                                        + day
                                                        + ".",
                                                fit.iuh.notification.entity.Notification.Type
                                                        .SCORING_DEADLINE_SOON,
                                                link,
                                                "deviation-due:"
                                                        + council.getId()
                                                        + ":"
                                                        + userId
                                                        + ":"
                                                        + due)));
                int pendingDeviations = flagged;
                if (pendingDeviations > 0 && StringUtils.hasText(council.getCreatedBy()))
                    userRepository
                            .findByPersonalId(council.getCreatedBy())
                            .ifPresent(
                                    creator ->
                                            messages.add(
                                                    new fit.iuh.notification.service
                                                            .NotificationService.Message(
                                                            creator.getId(),
                                                            "Còn phiếu chấm lệch chưa xử lý",
                                                            "“"
                                                                    + council.getName()
                                                                    + "”: còn "
                                                                    + pendingDeviations
                                                                    + " phiếu lệch chưa xử lý, hạn "
                                                                    + day
                                                                    + "; quá hạn sẽ chốt theo điểm hiện có.",
                                                            fit.iuh.notification.entity.Notification
                                                                    .Type.SCORING_DEADLINE_SOON,
                                                            link,
                                                            "deviation-due:"
                                                                    + council.getId()
                                                                    + ":creator:"
                                                                    + due)));
                missing.forEach(
                        (userId, n) ->
                                messages.add(
                                        new fit.iuh.notification.service.NotificationService
                                                .Message(
                                                userId,
                                                "Sắp hết hạn chấm sáng kiến",
                                                "Còn "
                                                        + n
                                                        + " sáng kiến chưa chấm, hạn "
                                                        + day
                                                        + ".",
                                                fit.iuh.notification.entity.Notification.Type
                                                        .SCORING_DEADLINE_SOON,
                                                link,
                                                "score-due:"
                                                        + council.getId()
                                                        + ":"
                                                        + userId
                                                        + ":"
                                                        + due)));
                int total = missing.values().stream().mapToInt(Integer::intValue).sum();
                if (total > 0 && StringUtils.hasText(council.getCreatedBy()))
                    userRepository
                            .findByPersonalId(council.getCreatedBy())
                            .ifPresent(
                                    creator ->
                                            messages.add(
                                                    new fit.iuh.notification.service
                                                            .NotificationService.Message(
                                                            creator.getId(),
                                                            "Hội đồng còn thiếu phiếu chấm",
                                                            "“"
                                                                    + council.getName()
                                                                    + "”: còn "
                                                                    + total
                                                                    + " lượt chấm, hạn "
                                                                    + day
                                                                    + "; tới hạn bài thiếu phiếu sẽ không đạt.",
                                                            fit.iuh.notification.entity.Notification
                                                                    .Type.SCORING_DEADLINE_SOON,
                                                            link,
                                                            "score-due:"
                                                                    + council.getId()
                                                                    + ":creator:"
                                                                    + due)));
                notifications.send(messages);
                sent += messages.size();
            }
        }
        return sent;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(
            value = {"councils", "innovations", "innovation"},
            allEntries = true)
    public CouncilDecisionResponse decideInnovation(
            String councilId, String innovationId, CouncilDecisionRequest request) {
        Council council =
                councilRepository
                        .findById(councilId)
                        .orElseThrow(() -> new AppException(ErrorCode.COUNCIL_NOT_EXISTED));
        assertCanManage(council);

        if (council.getStatus() != CouncilStatus.COMPLETED) {
            throw new AppException(ErrorCode.COUNCIL_NOT_COMPLETED);
        }

        councilInnovationRepository
                .findByCouncil_IdAndInnovation_Id(councilId, innovationId)
                .orElseThrow(() -> new AppException(ErrorCode.INNOVATION_NOT_ASSIGNED_TO_COUNCIL));

        Innovation innovation =
                innovationRepository
                        .findById(innovationId)
                        .orElseThrow(() -> new AppException(ErrorCode.INNOVATION_NOT_EXISTED));

        // Tương thích quy trình cũ: hội đồng đã đóng nhưng còn bài chờ xác nhận.
        boolean approved = concludeInnovation(council, innovation);

        return new CouncilDecisionResponse(
                councilId,
                innovation.getId(),
                innovation.getInnovationName(),
                approved ? "APPROVED" : "REJECTED",
                innovation.getStatus(),
                new Date());
    }

    /**
     * Chốt Đạt/Không đạt cho một sáng kiến đang chờ của hội đồng chấm điểm (yêu cầu đủ phiếu).
     *
     * @return {@code true} nếu đạt
     */
    private boolean concludeInnovation(Council council, Innovation innovation) {
        requireScoredInnovation(innovation);
        if (schoolVoting.legacyVoting(council))
            throw new AppException(
                    ErrorCode.INVALID_INNOVATION_STATUS,
                    "Kết quả Trường chỉ được chốt bằng đa số phiếu.");
        boolean departmentLevel =
                council.getReviewCouncilLevelEnum() == ReviewCouncilLevelEnum.KHOA;
        InnovationStatus pending =
                departmentLevel
                        ? InnovationStatus.PENDING_KHOA_REVIEW
                        : InnovationStatus.PENDING_TRUONG_REVIEW;
        if (innovation.getStatus() != pending)
            throw new AppException(ErrorCode.INNOVATION_ALREADY_DECIDED);
        boolean passed = passesCouncil(council, innovation);
        if (departmentLevel) {
            innovation.setStatus(
                    passed ? InnovationStatus.KHOA_APPROVED : InnovationStatus.KHOA_REJECTED);
        } else {
            innovation.setStatus(
                    passed ? InnovationStatus.TRUONG_APPROVED : InnovationStatus.TRUONG_REJECTED);
        }
        innovationRepository.save(innovation);
        return passed;
    }

    /** Đủ phiếu (bắt buộc) và trung bình các phiếu hợp lệ ≥ điểm đạt của đợt. */
    private boolean passesCouncil(Council council, Innovation innovation) {
        var all =
                reviewScoreRepository.findByCouncilMember_Council_IdAndInnovation_Id(
                        council.getId(), innovation.getId());
        CouncilScoringRules.requireComplete(council, innovation, all);
        var scores = CouncilScoringRules.eligibleScores(council, innovation, all);
        return CouncilScoringRules.passes(council.getInnovationRound(), scores);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(
            value = {"councils", "innovations", "innovation"},
            allEntries = true)
    public CouncilDecisionResponse publishInnovation(String councilId, String innovationId) {
        throw new AppException(
                ErrorCode.INVALID_INNOVATION_STATUS,
                "Sáng kiến đạt khi từ 50% phiếu Trường đồng ý trở lên và được công bố tự động khi tới giai đoạn Công bố.");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(
            value = {"councils", "innovations", "innovation"},
            allEntries = true)
    public CouncilScoreResponse updateScore(
            String councilId, String innovationId, String scoreId, CouncilScoreRequest request) {
        ReviewScore score = loadScoreInCouncil(councilId, innovationId, scoreId);

        User currentUser = getCurrentUser();
        // Chỉ chủ điểm được sửa phiếu của mình
        if (!currentUser.getId().equals(score.getCouncilMember().getUser().getId())) {
            throw new AppException(ErrorCode.SCORE_ACCESS_DENIED);
        }

        int total =
                CouncilScoringRules.total(
                        score.getCouncilMember().getCouncil().getInnovationRound(),
                        request.content());
        CouncilScoringRules.applyEvaluation(
                score.getCouncilMember().getCouncil().getInnovationRound(),
                request.content(),
                total);
        score.setActualScore(total);
        score.setScoreLevel(
                total
                                >= CouncilScoringRules.passingScore(
                                        score.getCouncilMember().getCouncil().getInnovationRound())
                        ? "DAT"
                        : "KHONG_DAT");
        score.setContent(request.content());
        score.setUpdatedAt(new Date());
        score.setUpdatedBy(currentUser.getPersonalId());

        ReviewScore saved = reviewScoreRepository.save(score);
        reviewScoreRepository.flush();
        reviewDeviations(
                score.getCouncilMember().getCouncil(), score.getInnovation(), saved.getId());
        approveIfAllScored(score.getCouncilMember().getCouncil(), score.getInnovation());
        return toScoreResponse(saved);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(value = "councils", allEntries = true)
    public void deleteScore(String councilId, String innovationId, String scoreId) {
        ReviewScore score = loadScoreInCouncil(councilId, innovationId, scoreId);

        User currentUser = getCurrentUser();
        // Chỉ chủ phiếu được xóa phiếu của mình
        boolean isOwner = currentUser.getId().equals(score.getCouncilMember().getUser().getId());
        if (!isOwner) {
            throw new AppException(ErrorCode.SCORE_ACCESS_DENIED);
        }

        Council council = score.getCouncilMember().getCouncil();
        Innovation innovation = score.getInnovation();
        reviewScoreRepository.delete(score);
        reviewScoreRepository.flush();
        reviewDeviations(council, innovation, null);
    }

    @Override
    @Transactional(readOnly = true)
    public List<CouncilScoreResponse> getInnovationScores(String councilId, String innovationId) {
        Council council =
                councilRepository
                        .findById(councilId)
                        .orElseThrow(() -> new AppException(ErrorCode.COUNCIL_NOT_EXISTED));
        assertCanView(council);

        CouncilInnovation assigned =
                councilInnovationRepository
                        .findByCouncil_IdAndInnovation_Id(councilId, innovationId)
                        .orElseThrow(
                                () ->
                                        new AppException(
                                                ErrorCode.INNOVATION_NOT_ASSIGNED_TO_COUNCIL));

        return CouncilScoringRules.eligibleScores(
                        council,
                        assigned.getInnovation(),
                        reviewScoreRepository.findByCouncilMember_Council_IdAndInnovation_Id(
                                councilId, innovationId))
                .stream()
                .map(this::toScoreResponse)
                .toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(value = "councils", allEntries = true)
    public CouncilResponse deleteCouncil(String councilId) {
        Council council =
                councilRepository
                        .lockById(councilId)
                        .orElseThrow(() -> new AppException(ErrorCode.COUNCIL_NOT_EXISTED));
        assertCanManage(council);

        // Soft delete: chuyển sang CANCELLED, giữ nguyên toàn bộ thành viên / phân công / điểm
        if (council.getStatus() == CouncilStatus.CANCELLED) {
            throw new AppException(ErrorCode.COUNCIL_STATUS_TRANSITION_INVALID);
        }
        assertStatusTransition(council.getStatus(), CouncilStatus.CANCELLED);
        council.setStatus(CouncilStatus.CANCELLED);

        Council saved = councilRepository.save(council);
        // bài của hội đồng vừa huỷ không bị bỏ lại:
        // chia sang các hội đồng còn hoạt động cùng cấp (không còn thì chờ hội đồng mới)
        if (council.getInnovationRound() != null)
            distribution.distribute(
                    council.getInnovationRound().getId(),
                    council.getReviewCouncilLevelEnum(),
                    council.getDepartment() == null ? null : council.getDepartment().getId(),
                    false,
                    getCurrentUser().getPersonalId());
        return councilMapper.toCouncilResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public CouncilScoringContext getScoringContext(String councilId, String innovationId) {
        Council council =
                councilRepository
                        .findDetailById(councilId)
                        .orElseThrow(() -> new AppException(ErrorCode.COUNCIL_NOT_EXISTED));
        User viewer = getCurrentUser();
        CouncilMember member =
                councilMemberRepository
                        .findByCouncil_IdAndUser_Id(councilId, viewer.getId())
                        .orElseThrow(() -> new AppException(ErrorCode.COUNCIL_MEMBER_NOT_EXISTED));
        CouncilInnovation assigned =
                councilInnovationRepository
                        .findByCouncil_IdAndInnovation_Id(councilId, innovationId)
                        .orElseThrow(
                                () ->
                                        new AppException(
                                                ErrorCode.INNOVATION_NOT_ASSIGNED_TO_COUNCIL));
        var criteria =
                CouncilScoringRules.criteria(council.getInnovationRound()).stream()
                        .sorted(
                                Comparator.comparing(
                                                ScoringCriteria::getSortOrder,
                                                Comparator.nullsLast(Integer::compareTo))
                                        .thenComparing(ScoringCriteria::getName))
                        .map(
                                c ->
                                        new CouncilScoringContext.Criterion(
                                                c.getId(),
                                                c.getName(),
                                                c.getMaxScore(),
                                                CouncilScoringRules.mode(c),
                                                c.getSubCriteria() == null
                                                        ? List.of()
                                                        : c.getSubCriteria().stream()
                                                                .sorted(
                                                                        Comparator.comparing(
                                                                                        SubCriteria
                                                                                                ::getSortOrder,
                                                                                        Comparator
                                                                                                .nullsLast(
                                                                                                        Integer
                                                                                                                ::compareTo))
                                                                                .thenComparing(
                                                                                        SubCriteria
                                                                                                ::getName))
                                                                .map(
                                                                        sub ->
                                                                                new CouncilScoringContext
                                                                                        .Child(
                                                                                        sub.getId(),
                                                                                        sub
                                                                                                .getName(),
                                                                                        sub
                                                                                                .getMaxScore()))
                                                                .toList()))
                        .toList();
        String reason = null;
        if (schoolVoting.legacyVoting(council)) {
            reason = "Hội đồng Trường này dùng phiếu đồng ý / không đồng ý.";
        } else if (!assigned.getInnovation().isScore()) {
            reason = "Sáng kiến này chỉ theo dõi, không chấm điểm.";
        } else if (council.getStatus() == CouncilStatus.COMPLETED
                || council.getStatus() == CouncilStatus.CANCELLED) {
            reason = "Hội đồng đã kết thúc hoặc bị hủy.";
        } else {
            try {
                CouncilScoringRules.validateDefinition(
                        CouncilScoringRules.criteria(council.getInnovationRound()));
                InnovationSchedule.requireScoring(
                        council.getInnovationRound(),
                        council.getReviewCouncilLevelEnum(),
                        departmentOf(council),
                        InnovationSchedule.today());
                CouncilSchedule.requireWorkingDay(council, InnovationSchedule.today());
            } catch (AppException error) {
                reason = error.getMessage();
            }
        }
        CouncilScoreResponse own =
                reviewScoreRepository
                        .findByCouncilMember_Council_IdAndInnovation_Id(councilId, innovationId)
                        .stream()
                        .filter(
                                sc ->
                                        sc.getCouncilMember() != null
                                                && Objects.equals(
                                                        member.getId(),
                                                        sc.getCouncilMember().getId()))
                        .findFirst()
                        .map(this::toScoreResponse)
                        .orElse(null);
        return new CouncilScoringContext(
                criteria,
                own,
                reason == null,
                reason,
                CouncilScoringRules.passingScore(council.getInnovationRound()),
                CouncilScoringRules.isAuthor(assigned.getInnovation(), viewer)
                        ? CouncilScoringRules.AUTHOR_WARNING
                        : null);
    }

    // ── Chấm lệch ──────────────────────────────────────────────────────────────

    /**
     * Kiểm tra chấm lệch của một sáng kiến sau mỗi lần lưu / sửa / xoá phiếu (chỉ khi mọi thành
     * viên hợp lệ đã chấm). Phiếu vừa sửa bị lệch thì về "chờ xử lý"; phiếu người khác đã được chấp
     * nhận / yêu cầu chấm lại thì giữ trạng thái.
     */
    private void reviewDeviations(Council council, Innovation innovation, String changedScoreId) {
        if (council == null || innovation == null || schoolVoting.legacyVoting(council)) return;
        List<ReviewScore> all =
                reviewScoreRepository.findByCouncilMember_Council_IdAndInnovation_Id(
                        council.getId(), innovation.getId());
        List<ReviewScore> eligible = CouncilScoringRules.eligibleScores(council, innovation, all);
        boolean complete = true;
        try {
            CouncilScoringRules.requireComplete(council, innovation, all);
        } catch (AppException notYet) {
            complete = false;
        }
        InnovationRound round = council.getInnovationRound();
        var definition = CouncilScoringRules.criteria(round);
        Map<String, ScoreDeviationRules.Finding> findings = new HashMap<>();
        int newlyFlagged = 0;
        if (complete) {
            var criteria =
                    definition.stream()
                            .map(
                                    c ->
                                            new ScoreDeviationRules.Criterion(
                                                    c.getId(), c.getName(), c.getMaxScore()))
                            .toList();
            var sheets =
                    eligible.stream()
                            .map(
                                    sc ->
                                            new ScoreDeviationRules.Sheet(
                                                    sc.getId(),
                                                    sc.getActualScore(),
                                                    ScoreDeviationRules.criterionPoints(
                                                            definition, sc.getContent())))
                            .toList();
            ScoreDeviationRules.analyse(
                            sheets,
                            criteria,
                            CouncilScoringRules.deviationThreshold(round),
                            CouncilScoringRules.criterionDeviationPct(round),
                            CouncilScoringRules.passingScore(round))
                    .forEach(f -> findings.put(f.sheetId(), f));
        }
        for (ReviewScore score : eligible) {
            ReviewScore.DeviationStatus before =
                    score.getDeviationStatus() == null
                            ? ReviewScore.DeviationStatus.NONE
                            : score.getDeviationStatus();
            ScoreDeviationRules.Finding finding = findings.get(score.getId());
            ReviewScore.DeviationStatus after;
            if (finding == null) {
                // chưa đủ phiếu để so: giữ yêu cầu chấm lại đang mở và quyết định chấp nhận đã có,
                // bỏ cờ lệch chưa xử lý
                after =
                        before == ReviewScore.DeviationStatus.RESCORE_REQUESTED
                                        || before == ReviewScore.DeviationStatus.ACCEPTED
                                ? before
                                : ReviewScore.DeviationStatus.NONE;
                if (after == ReviewScore.DeviationStatus.NONE) {
                    score.setDeviationValue(null);
                    score.setDeviationDetail(null);
                }
            } else {
                score.setDeviationValue(Math.round(finding.deviation() * 100) / 100.0);
                score.setDeviationDetail(deviationDetail(finding));
                if (!finding.flagged()) after = ReviewScore.DeviationStatus.NONE;
                else if (!Objects.equals(score.getId(), changedScoreId)
                        && (before == ReviewScore.DeviationStatus.ACCEPTED
                                || before == ReviewScore.DeviationStatus.RESCORE_REQUESTED))
                    after = before;
                else after = ReviewScore.DeviationStatus.FLAGGED;
            }
            if (after == ReviewScore.DeviationStatus.FLAGGED
                    && before != ReviewScore.DeviationStatus.FLAGGED) newlyFlagged++;
            score.setDeviationStatus(after);
            reviewScoreRepository.save(score);
        }
        if (newlyFlagged > 0) notifyDeviation(council, innovation, newlyFlagged);
    }

    /**
     * Báo người tạo hội đồng khi có phiếu vừa chuyển sang lệch (chỉ lúc chuyển trạng thái, nên
     * không gửi lặp).
     */
    private void notifyDeviation(Council council, Innovation innovation, int flagged) {
        if (!StringUtils.hasText(council.getCreatedBy())) return;
        userRepository
                .findByPersonalId(council.getCreatedBy())
                .ifPresent(
                        creator ->
                                notifications.send(
                                        List.of(
                                                new fit.iuh.notification.service.NotificationService
                                                        .Message(
                                                        creator.getId(),
                                                        "Phát hiện phiếu chấm lệch",
                                                        "“"
                                                                + innovation.getInnovationName()
                                                                + "”: "
                                                                + flagged
                                                                + " phiếu lệch nhiều so với hội đồng — yêu cầu chấm lại hoặc chấp nhận kèm lý do.",
                                                        fit.iuh.notification.entity.Notification
                                                                .Type.SCORE_DEVIATION_FLAGGED,
                                                        "/councils/" + council.getId(),
                                                        null))));
    }

    /** Chi tiết lệch lưu vào phiếu (JSON): trung vị, có đảo kết quả không và các tiêu chí lệch. */
    private static tools.jackson.databind.JsonNode deviationDetail(
            ScoreDeviationRules.Finding finding) {
        var factory = tools.jackson.databind.node.JsonNodeFactory.instance;
        var detail = factory.objectNode();
        detail.put("median", Math.round(finding.median() * 100) / 100.0);
        detail.put("flipsResult", finding.flipsResult());
        var criteria = factory.arrayNode();
        for (var gap : finding.criteria()) {
            var item = factory.objectNode();
            item.put("criterionId", gap.criterionId());
            item.put("name", gap.name());
            item.put("score", gap.score());
            item.put("median", gap.median());
            item.put("gap", Math.round(gap.gap() * 100) / 100.0);
            item.put("maxScore", gap.maxScore());
            criteria.add(item);
        }
        detail.set("criteria", criteria);
        return detail;
    }

    @Override
    @Transactional(readOnly = true)
    public CouncilDeviationResponse getDeviations(String councilId) {
        Council council =
                councilRepository
                        .findDetailById(councilId)
                        .orElseThrow(() -> new AppException(ErrorCode.COUNCIL_NOT_EXISTED));
        assertCanManage(council);
        List<ReviewScore> all = reviewScoreRepository.findByCouncilMember_Council_Id(councilId);
        List<CouncilDeviationResponse.Sheet> sheets =
                all.stream()
                        .filter(
                                sc ->
                                        sc.getDeviationStatus() != null
                                                && sc.getDeviationStatus()
                                                        != ReviewScore.DeviationStatus.NONE)
                        .sorted(
                                Comparator.comparing(
                                                (ReviewScore sc) ->
                                                        !sc.getDeviationStatus().pending())
                                        .thenComparing(
                                                sc -> sc.getInnovation().getInnovationName(),
                                                Comparator.nullsLast(String::compareTo)))
                        .map(
                                sc ->
                                        new CouncilDeviationResponse.Sheet(
                                                sc.getId(),
                                                sc.getInnovation().getId(),
                                                sc.getInnovation().getInnovationName(),
                                                sc.getCouncilMember().getUser().getId(),
                                                sc.getCouncilMember().getUser().getFullName(),
                                                sc.getActualScore(),
                                                sc.getDeviationValue(),
                                                sc.getDeviationDetail(),
                                                sc.getDeviationStatus().name(),
                                                sc.getDeviationReason(),
                                                sc.getDeviationResolvedBy(),
                                                sc.getDeviationResolvedAt(),
                                                sc.getRescoreCount()))
                        .toList();
        Map<String, List<ReviewScore>> byMember =
                all.stream()
                        .filter(sc -> sc.getDeviationValue() != null)
                        .collect(
                                Collectors.groupingBy(
                                        sc -> sc.getCouncilMember().getUser().getId(),
                                        LinkedHashMap::new,
                                        Collectors.toList()));
        List<CouncilDeviationResponse.MemberBias> members =
                byMember.values().stream()
                        .map(
                                list -> {
                                    User u = list.getFirst().getCouncilMember().getUser();
                                    double avg =
                                            list.stream()
                                                    .mapToDouble(ReviewScore::getDeviationValue)
                                                    .average()
                                                    .orElse(0);
                                    int flagged =
                                            (int)
                                                    list.stream()
                                                            .filter(
                                                                    sc ->
                                                                            sc.getDeviationStatus()
                                                                                    != ReviewScore
                                                                                            .DeviationStatus
                                                                                            .NONE)
                                                            .count();
                                    return new CouncilDeviationResponse.MemberBias(
                                            u.getId(),
                                            u.getFullName(),
                                            list.size(),
                                            Math.round(avg * 100) / 100.0,
                                            flagged);
                                })
                        .sorted(
                                Comparator.comparingDouble(
                                        (CouncilDeviationResponse.MemberBias b) ->
                                                -Math.abs(b.averageDeviation())))
                        .toList();
        InnovationRound round = council.getInnovationRound();
        return new CouncilDeviationResponse(
                CouncilScoringRules.deviationThreshold(round),
                CouncilScoringRules.criterionDeviationPct(round),
                sheets,
                members);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(
            value = {"councils", "innovations", "innovation"},
            allEntries = true)
    public CouncilScoreResponse requestRescore(String councilId, String scoreId, String reason) {
        ReviewScore score = deviationScore(councilId, scoreId, reason);
        if (score.getDeviationStatus() != ReviewScore.DeviationStatus.FLAGGED
                && score.getDeviationStatus() != ReviewScore.DeviationStatus.ACCEPTED)
            throw new AppException(
                    ErrorCode.INVALID_REQUEST, "Chỉ yêu cầu chấm lại phiếu đang bị đánh dấu lệch.");
        User actor = getCurrentUser();
        score.setDeviationStatus(ReviewScore.DeviationStatus.RESCORE_REQUESTED);
        score.setDeviationReason(reason.trim());
        score.setDeviationResolvedBy(actor.getFullName());
        score.setDeviationResolvedAt(new Date());
        score.setRescoreCount((score.getRescoreCount() == null ? 0 : score.getRescoreCount()) + 1);
        ReviewScore saved = reviewScoreRepository.save(score);
        audit.save(new AdminAuditEvent(actor.getPersonalId(), "SCORE_RESCORE_REQUESTED", scoreId));
        User member = score.getCouncilMember().getUser();
        notifications.send(
                List.of(
                        new fit.iuh.notification.service.NotificationService.Message(
                                member.getId(),
                                "Yêu cầu chấm lại sáng kiến",
                                "Phiếu chấm “"
                                        + score.getInnovation().getInnovationName()
                                        + "” lệch nhiều so với các thành viên khác. Lý do: "
                                        + reason.trim(),
                                fit.iuh.notification.entity.Notification.Type.RESCORE_REQUESTED,
                                "/councils/" + councilId,
                                "rescore:" + scoreId + ":" + saved.getRescoreCount())));
        return toScoreResponse(saved);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(
            value = {"councils", "innovations", "innovation"},
            allEntries = true)
    public CouncilScoreResponse acceptDeviation(String councilId, String scoreId, String reason) {
        ReviewScore score = deviationScore(councilId, scoreId, reason);
        if (score.getDeviationStatus() == null || !score.getDeviationStatus().pending())
            throw new AppException(
                    ErrorCode.INVALID_REQUEST, "Phiếu không ở trạng thái chờ xử lý lệch.");
        User actor = getCurrentUser();
        score.setDeviationStatus(ReviewScore.DeviationStatus.ACCEPTED);
        score.setDeviationReason(reason.trim());
        score.setDeviationResolvedBy(actor.getFullName());
        score.setDeviationResolvedAt(new Date());
        ReviewScore saved = reviewScoreRepository.save(score);
        reviewScoreRepository.flush();
        audit.save(new AdminAuditEvent(actor.getPersonalId(), "SCORE_DEVIATION_ACCEPTED", scoreId));
        approveIfAllScored(score.getCouncilMember().getCouncil(), score.getInnovation());
        return toScoreResponse(saved);
    }

    /**
     * Phiếu thuộc hội đồng, người gọi quản lý được hội đồng, hội đồng còn hoạt động, sáng kiến chưa
     * chốt, có lý do.
     */
    private ReviewScore deviationScore(String councilId, String scoreId, String reason) {
        Council council =
                councilRepository
                        .findDetailById(councilId)
                        .orElseThrow(() -> new AppException(ErrorCode.COUNCIL_NOT_EXISTED));
        assertCanManage(council);
        if (council.getStatus() == CouncilStatus.COMPLETED
                || council.getStatus() == CouncilStatus.CANCELLED)
            throw new AppException(ErrorCode.COUNCIL_COMPLETED_CANNOT_MODIFY);
        if (!StringUtils.hasText(reason) || reason.trim().length() > 2000)
            throw new AppException(
                    ErrorCode.INVALID_REQUEST, "Vui lòng nhập lý do (tối đa 2000 ký tự).");
        ReviewScore score =
                reviewScoreRepository
                        .findById(scoreId)
                        .orElseThrow(() -> new AppException(ErrorCode.SCORE_NOT_EXISTED));
        if (score.getCouncilMember() == null
                || !councilId.equals(score.getCouncilMember().getCouncil().getId()))
            throw new AppException(ErrorCode.SCORE_NOT_EXISTED);
        if (score.getInnovation().getStatus()
                != CouncilScoringRules.pendingStatus(council.getReviewCouncilLevelEnum()))
            throw new AppException(
                    ErrorCode.INNOVATION_ALREADY_DECIDED, "Sáng kiến đã được chốt kết quả.");
        return score;
    }

    // ── Chia hội đồng ──────────────────────────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public fit.iuh.innovation.dto.request.council.CouncilPlanning.PlanResponse planCouncils(
            fit.iuh.innovation.dto.request.council.CouncilPlanning.PlanRequest request) {
        requirePlanScope(request.level(), request.departmentId());
        return distribution.plan(request);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(
            value = {"councils", "innovations", "innovation"},
            allEntries = true)
    public List<CouncilResponse> createCouncils(
            fit.iuh.innovation.dto.request.council.CouncilPlanning.BatchRequest request) {
        Department department = requirePlanScope(request.level(), request.departmentId());
        Set<String> seen = new HashSet<>();
        for (var c : request.councils())
            for (var m : c.members())
                if (!seen.add(m.userId()))
                    throw new AppException(
                            ErrorCode.DUPLICATE_COUNCIL_MEMBER,
                            "Mỗi giảng viên chỉ nằm trong một hội đồng của phương án (công bằng khối lượng chấm).");
        List<Council> created = new ArrayList<>();
        String deptId = department == null ? null : department.getId();
        // bài trong phương án có thể đang ở hội đồng cũ (chưa ai chấm)
        // → chuyển sang; bài chưa có hội đồng → phân công
        Map<String, Council> moves = new LinkedHashMap<>();
        for (var c : request.councils()) {
            var members =
                    c.members().stream()
                            .map(m -> new CouncilMemberCreateRequest(m.userId(), m.role()))
                            .toList();
            Council council =
                    createCouncilEntity(
                            new CouncilCreateRequest(
                                    null,
                                    c.name(),
                                    null,
                                    request.level(),
                                    deptId,
                                    request.roundId(),
                                    members,
                                    request.startDate(),
                                    request.endDate()),
                            request.level(),
                            department,
                            false);
            List<String> fresh = new ArrayList<>();
            for (String innovationId :
                    c.innovationIds() == null ? List.<String>of() : c.innovationIds()) {
                if (councilInnovationRepository.existsElsewhere(
                        innovationId, request.level(), request.roundId(), council.getId()))
                    moves.put(innovationId, council);
                else fresh.add(innovationId);
            }
            if (!fresh.isEmpty())
                assignInnovationsToCouncil(
                        council.getId(), new CouncilAssignInnovationRequest(fresh));
            created.add(council);
        }
        if (!moves.isEmpty())
            distribution.move(
                    request.roundId(),
                    request.level(),
                    deptId,
                    moves,
                    getCurrentUser().getPersonalId());
        // bài mới phát sinh sau khi xem trước: chia nốt cho đều;
        // bài người dùng đã gỡ ("chưa xếp") thì giữ ngoài
        distribution.distribute(
                request.roundId(),
                request.level(),
                department == null ? null : department.getId(),
                false,
                getCurrentUser().getPersonalId(),
                false,
                request.heldInnovationIds() == null
                        ? Set.of()
                        : Set.copyOf(request.heldInnovationIds()));
        return councilResponses(created);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(
            value = {"councils", "innovations", "innovation"},
            allEntries = true)
    public CouncilResponse moveInnovation(
            String councilId, String innovationId, String targetCouncilId) {
        if (!StringUtils.hasText(targetCouncilId))
            throw new AppException(ErrorCode.INVALID_REQUEST, "Chọn hội đồng nhận.");
        Council source =
                councilRepository
                        .lockById(councilId)
                        .orElseThrow(() -> new AppException(ErrorCode.COUNCIL_NOT_EXISTED));
        Council target =
                councilRepository
                        .lockById(targetCouncilId)
                        .orElseThrow(() -> new AppException(ErrorCode.COUNCIL_NOT_EXISTED));
        assertCanManage(source);
        assertCanManage(target);
        boolean sameScope =
                source.getReviewCouncilLevelEnum() == target.getReviewCouncilLevelEnum()
                        && source.getInnovationRound() != null
                        && target.getInnovationRound() != null
                        && source.getInnovationRound()
                                .getId()
                                .equals(target.getInnovationRound().getId())
                        && (source.getReviewCouncilLevelEnum() == ReviewCouncilLevelEnum.TRUONG
                                || source.getDepartment() != null
                                        && target.getDepartment() != null
                                        && source.getDepartment()
                                                .getId()
                                                .equals(target.getDepartment().getId()));
        if (!sameScope || source.getId().equals(target.getId()))
            throw new AppException(
                    ErrorCode.INVALID_REQUEST,
                    "Chỉ chuyển sang hội đồng khác cùng cấp, cùng đợt"
                            + (source.getReviewCouncilLevelEnum() == ReviewCouncilLevelEnum.KHOA
                                    ? ", cùng khoa."
                                    : "."));
        if (target.getStatus() != CouncilStatus.NEW
                && target.getStatus() != CouncilStatus.IN_PROGRESS)
            throw new AppException(
                    ErrorCode.COUNCIL_STATUS_INVALID, "Hội đồng nhận đã đóng hoặc đã huỷ.");
        CouncilInnovation link =
                councilInnovationRepository
                        .findByCouncil_IdAndInnovation_Id(councilId, innovationId)
                        .orElseThrow(() -> new AppException(ErrorCode.INNOVATION_NOT_EXISTED));
        Innovation idea = link.getInnovation();
        long eligible =
                target.getCouncilMembers().stream().filter(m -> m.getUser() != null).count();
        if (eligible < fit.iuh.innovation.service.council.support.CouncilPlanner.MIN_REVIEWERS)
            throw new AppException(
                    ErrorCode.INVALID_REQUEST,
                    "“" + target.getName() + "” chỉ có " + eligible + " thành viên (cần ≥ 3).");
        String deptId = source.getDepartment() == null ? null : source.getDepartment().getId();
        int moved =
                distribution.move(
                        source.getInnovationRound().getId(),
                        source.getReviewCouncilLevelEnum(),
                        deptId,
                        Map.of(innovationId, target),
                        getCurrentUser().getPersonalId());
        if (moved == 0)
            throw new AppException(
                    ErrorCode.INVALID_REQUEST,
                    "Bài đã có phiếu chấm hoặc đã có kết quả — không chuyển được.");
        return councilMapper.toCouncilResponse(
                councilRepository.findById(councilId).orElse(source));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(
            value = {"councils", "innovations", "innovation"},
            allEntries = true)
    public fit.iuh.innovation.dto.request.council.CouncilPlanning.DistributeResponse
            distributeInnovations(
                    fit.iuh.innovation.dto.request.council.CouncilPlanning.DistributeRequest
                            request) {
        Department department = requirePlanScope(request.level(), request.departmentId());
        // khoá đợt: cùng khoá với lập hội đồng,
        // để hai lần phân bổ đồng thời không gán một sáng kiến hai lần
        innovationRoundRepository
                .findForCouncilCreation(request.roundId())
                .orElseThrow(() -> new AppException(ErrorCode.INNOVATION_ROUND_NOT_FOUND));
        return distribution.distribute(
                request.roundId(),
                request.level(),
                department == null ? null : department.getId(),
                Boolean.TRUE.equals(request.rebalance()),
                getCurrentUser().getPersonalId());
    }

    /**
     * Cấp Trường: QLKH / quản trị. Cấp Khoa: QLKH / quản trị, hoặc Quản trị viên khoa của đúng
     * khoa.
     */
    private Department requirePlanScope(ReviewCouncilLevelEnum level, String departmentId) {
        User user = getCurrentUser();
        if (level == ReviewCouncilLevelEnum.TRUONG) {
            if (!isGlobalUser(user)) throw new AppException(ErrorCode.COUNCIL_MANAGE_DENIED);
            return null;
        }
        if (!StringUtils.hasText(departmentId))
            throw new AppException(ErrorCode.DEPARTMENT_NOT_EXISTED);
        Department department =
                departmentRepository
                        .findById(departmentId)
                        .orElseThrow(() -> new AppException(ErrorCode.DEPARTMENT_NOT_EXISTED));
        if (!isGlobalUser(user)
                && !(hasAnyRole(user, PredefinedRole.QUAN_TRI_VIEN_KHOA)
                        && user.getDepartment() != null
                        && department.getId().equals(user.getDepartment().getId())))
            throw new AppException(ErrorCode.COUNCIL_DEPARTMENT_SCOPE_DENIED);
        return department;
    }

    /**
     * Hội đồng Trường: khoá danh sách thành viên sau phiếu đầu tiên (phiếu bầu cũ hoặc phiếu chấm).
     */
    private void requireEditableRoster(Council council) {
        if (council.getReviewCouncilLevelEnum() != ReviewCouncilLevelEnum.TRUONG) return;
        schoolVoting.requireEditableRoster(council);
        if (reviewScoreRepository.existsByCouncilMember_Council_Id(council.getId()))
            throw new AppException(
                    ErrorCode.COUNCIL_COMPLETED_CANNOT_MODIFY,
                    "Danh sách thành viên đã khóa sau phiếu chấm đầu tiên.");
    }

    // ── Hàm hỗ trợ ─────────────────────────────────────────────────────────────

    /** Chặn thao tác chấm trên sáng kiến "chỉ theo dõi" (không chấm điểm). */
    private void requireScoredInnovation(Innovation innovation) {
        if (!innovation.isScore())
            throw new AppException(
                    ErrorCode.INVALID_INNOVATION_STATUS,
                    "Sáng kiến này chỉ theo dõi, không chấm điểm.");
    }

    /**
     * Chuyển danh sách hội đồng sang response kèm tiến độ chấm; nạp thành viên, phân công và phiếu
     * theo lô (3 truy vấn) thay vì N+1.
     */
    private List<CouncilResponse> councilResponses(List<Council> councils) {
        if (councils.isEmpty()) return List.of();
        List<String> ids = councils.stream().map(Council::getId).toList();
        councilRepository.findWithMembersByIds(ids);
        Map<String, List<CouncilInnovation>> assignments =
                councilInnovationRepository.findForProgress(ids).stream()
                        .collect(Collectors.groupingBy(ci -> ci.getCouncil().getId()));
        Map<String, List<ReviewScore>> scores =
                reviewScoreRepository.findForProgress(ids).stream()
                        .collect(
                                Collectors.groupingBy(
                                        s -> s.getCouncilMember().getCouncil().getId()));
        return councils.stream()
                .map(
                        c ->
                                councilMapper
                                        .toCouncilResponse(c)
                                        .withProgress(
                                                CouncilProgress.calculate(
                                                        c,
                                                        assignments.getOrDefault(
                                                                c.getId(), List.of()),
                                                        scores.getOrDefault(c.getId(), List.of()))))
                .toList();
    }

    /**
     * Vai trò của người đang đăng nhập (user luôn là người gọi) theo token — đã mở rộng theo phân
     * cấp ADMIN; DB của admin chỉ có ADMIN nên không đọc user.getRoles().
     */
    private boolean hasAnyRole(User user, String... roleNames) {
        return user != null && fit.iuh.shared.security.CurrentRoles.has(roleNames);
    }

    /** Quản trị hệ thống / QLKH-HTQT: quyền toàn hệ thống, bỏ qua scope khoa. */
    private boolean isGlobalUser(User user) {
        return hasAnyRole(user, PredefinedRole.ADMIN_ROLE, PredefinedRole.QUAN_TRI_VIEN_QLKH_HTQT);
    }

    /** Hội đồng và người dùng cùng khoa. */
    private boolean sameDepartment(Council council, User user) {
        return council.getDepartment() != null
                && user.getDepartment() != null
                && council.getDepartment().getId().equals(user.getDepartment().getId());
    }

    /** Được xem hội đồng: Admin/QLKH, thành viên hội đồng, hoặc quản trị viên khoa của khoa đó. */
    private void assertCanView(Council council) {
        User currentUser = getCurrentUser();
        if (isGlobalUser(currentUser)) {
            return;
        }
        if (councilMemberRepository.existsByCouncil_IdAndUser_Id(
                council.getId(), currentUser.getId())) {
            return;
        }
        if (sameDepartment(council, currentUser)
                && hasAnyRole(currentUser, PredefinedRole.QUAN_TRI_VIEN_KHOA)) {
            return;
        }
        throw new AppException(ErrorCode.COUNCIL_ACCESS_DENIED);
    }

    /**
     * Quyền QUẢN LÝ (ghi) hội đồng, chống IDOR:
     *
     * <ul>
     *   <li>Admin/QLKH: luôn được;
     *   <li>cấp Trường: Chủ tịch hội đồng đó;
     *   <li>cấp Khoa: quản trị viên khoa cùng khoa với hội đồng.
     * </ul>
     */
    private void assertCanManage(Council council) {
        User currentUser = getCurrentUser();
        if (isGlobalUser(currentUser)) {
            return;
        }
        if (council.getReviewCouncilLevelEnum() == ReviewCouncilLevelEnum.TRUONG) {
            // Chủ tịch là vai trò trong hội đồng (tạm thời), không còn là vai trò tài khoản
            if (councilMemberRepository.isActiveChair(
                    council.getId(), currentUser.getPersonalId())) {
                return;
            }
            throw new AppException(ErrorCode.COUNCIL_MANAGE_DENIED);
        }
        if (!hasAnyRole(currentUser, PredefinedRole.QUAN_TRI_VIEN_KHOA)) {
            throw new AppException(ErrorCode.COUNCIL_MANAGE_DENIED);
        }
        if (sameDepartment(council, currentUser)) {
            return;
        }
        throw new AppException(ErrorCode.COUNCIL_MANAGE_DENIED);
    }

    /**
     * Tải phiếu chấm để sửa/xóa và xác minh: hội đồng còn hoạt động (không phải biểu quyết cũ),
     * phiếu thuộc đúng hội đồng + sáng kiến, sáng kiến chưa chốt, đang trong lịch chấm và lịch làm
     * việc.
     */
    private ReviewScore loadScoreInCouncil(String councilId, String innovationId, String scoreId) {
        Council council =
                councilRepository
                        .findById(councilId)
                        .orElseThrow(() -> new AppException(ErrorCode.COUNCIL_NOT_EXISTED));

        if (council.getStatus() == CouncilStatus.COMPLETED
                || council.getStatus() == CouncilStatus.CANCELLED) {
            throw new AppException(ErrorCode.COUNCIL_COMPLETED_CANNOT_MODIFY);
        }

        if (schoolVoting.legacyVoting(council))
            throw new AppException(
                    ErrorCode.INVALID_INNOVATION_STATUS, "Phiếu Trường không được sửa hoặc xóa.");

        councilInnovationRepository
                .findByCouncil_IdAndInnovation_Id(councilId, innovationId)
                .orElseThrow(() -> new AppException(ErrorCode.INNOVATION_NOT_ASSIGNED_TO_COUNCIL));

        ReviewScore score =
                reviewScoreRepository
                        .findById(scoreId)
                        .orElseThrow(() -> new AppException(ErrorCode.SCORE_NOT_EXISTED));

        boolean belongs =
                score.getInnovation() != null
                        && innovationId.equals(score.getInnovation().getId())
                        && score.getCouncilMember() != null
                        && score.getCouncilMember().getCouncil() != null
                        && councilId.equals(score.getCouncilMember().getCouncil().getId());
        if (!belongs) {
            throw new AppException(ErrorCode.SCORE_NOT_EXISTED);
        }
        requireScoredInnovation(score.getInnovation());
        if (score.getInnovation().getStatus() != null
                && score.getInnovation().getStatus()
                        != CouncilScoringRules.pendingStatus(council.getReviewCouncilLevelEnum()))
            throw new AppException(
                    ErrorCode.INNOVATION_ALREADY_DECIDED,
                    "Sáng kiến đã được chốt kết quả, không sửa phiếu được.");
        InnovationSchedule.requireScoring(
                council.getInnovationRound(),
                council.getReviewCouncilLevelEnum(),
                departmentOf(council),
                InnovationSchedule.today());
        CouncilSchedule.requireWorkingDay(council, InnovationSchedule.today());
        return score;
    }

    /** Chuyển phiếu chấm sang response (kèm trạng thái lệch). */
    private CouncilScoreResponse toScoreResponse(ReviewScore score) {
        return new CouncilScoreResponse(
                score.getId(),
                score.getInnovation() != null ? score.getInnovation().getId() : null,
                score.getInnovation() != null ? score.getInnovation().getInnovationName() : null,
                score.getCouncilMember().getId(),
                score.getCouncilMember().getUser().getFullName(),
                score.getActualScore(),
                score.getScoreLevel(),
                score.getContent(),
                score.getCreatedAt(),
                score.getDeviationStatus() == null ? "NONE" : score.getDeviationStatus().name(),
                score.getDeviationValue(),
                score.getDeviationDetail(),
                score.getDeviationReason(),
                score.getRescoreCount());
    }

    /**
     * Chuyển trạng thái hội đồng hợp lệ:
     *
     * <ul>
     *   <li>NEW → IN_PROGRESS, CANCELLED;
     *   <li>IN_PROGRESS → COMPLETED, CANCELLED, NEW (khi hết bài);
     *   <li>COMPLETED, CANCELLED là trạng thái kết thúc.
     * </ul>
     */
    private void assertStatusTransition(CouncilStatus from, CouncilStatus to) {
        boolean allowed =
                switch (from) {
                    case NEW -> to == CouncilStatus.IN_PROGRESS || to == CouncilStatus.CANCELLED;
                    case IN_PROGRESS ->
                            to == CouncilStatus.COMPLETED
                                    || to == CouncilStatus.CANCELLED
                                    || to == CouncilStatus.NEW;
                    case COMPLETED, CANCELLED -> false;
                };
        if (!allowed) {
            throw new AppException(ErrorCode.COUNCIL_STATUS_TRANSITION_INVALID);
        }
    }

    /** Đợt phải còn hoạt động (không bị tắt / hoàn tất, chưa quá ngày kết thúc). */
    private void validateRoundForCouncil(InnovationRound round) {
        InnovationRoundStatus status = round.getInnovationRoundStatus();
        if (status == InnovationRoundStatus.DISABLED || status == InnovationRoundStatus.COMPLETE) {
            throw new AppException(ErrorCode.INNOVATION_ROUND_NOT_ACTIVE);
        }
        if (round.getEndDate() != null && round.getEndDate().before(new Date())) {
            throw new AppException(ErrorCode.INNOVATION_ROUND_NOT_ACTIVE);
        }
    }

    /** {@code finishAt} (API cũ) không được ở quá khứ. */
    private void validateFinishAt(Date finishAt) {
        if (finishAt != null && finishAt.before(new Date())) {
            throw new AppException(ErrorCode.COUNCIL_FINISH_AT_INVALID);
        }
    }

    /**
     * Loại ký tự wildcard (%, _, \) khỏi keyword tìm kiếm theo JPQL ILIKE để người dùng không thể
     * dùng làm pattern.
     */
    private String sanitizeKeyword(String keyword) {
        if (!StringUtils.hasText(keyword)) {
            return null;
        }
        return keyword.replace("%", "").replace("_", "").replace("\\", "").trim();
    }

    /** Cơ cấu khi lập hội đồng: ít nhất 3 người, có Chủ tịch, Thư ký và ít nhất một Ủy viên. */
    private void validateCouncilMembers(List<CouncilMemberCreateRequest> memberRequests) {
        if (memberRequests == null || memberRequests.size() < 3) {
            throw new AppException(ErrorCode.COUNCIL_MEMBER_INVALID);
        }

        boolean hasChairperson =
                memberRequests.stream().anyMatch(m -> m.role() == CouncilRole.CHU_TICH);
        boolean hasSecretary =
                memberRequests.stream().anyMatch(m -> m.role() == CouncilRole.THU_KY);
        boolean hasMember = memberRequests.stream().anyMatch(m -> m.role() == CouncilRole.UY_VIEN);

        if (!hasChairperson || !hasSecretary || !hasMember) {
            throw new AppException(ErrorCode.COUNCIL_MEMBER_INVALID);
        }
    }

    /** Cơ cấu sau khi bỏ thành viên: ít nhất 3 người, còn Chủ tịch, Thư ký và Ủy viên. */
    private void validateCouncilMembersList(List<CouncilMember> members) {
        if (members == null || members.size() < 3) {
            throw new AppException(ErrorCode.COUNCIL_MEMBER_INVALID);
        }

        boolean hasChairperson =
                members.stream().anyMatch(m -> m.getRole() == CouncilRole.CHU_TICH);
        boolean hasSecretary = members.stream().anyMatch(m -> m.getRole() == CouncilRole.THU_KY);
        boolean hasMember = members.stream().anyMatch(m -> m.getRole() == CouncilRole.UY_VIEN);

        if (!hasChairperson || !hasSecretary || !hasMember) {
            throw new AppException(ErrorCode.COUNCIL_MEMBER_INVALID);
        }
    }

    /**
     * Ràng buộc nghiệp vụ khi gán 1 user vào 1 HĐ cụ thể: là giảng viên đang hoạt động ({@link
     * fit.iuh.innovation.service.council.support.CouncilEligibility}), chưa ngồi hội đồng cùng cấp
     * khác trong đợt, không trùng Chủ tịch/Thư ký, cùng khoa với HĐ cấp Khoa. Vai trò trong HĐ nằm
     * ở {@code CouncilMember.role}, không cần vai trò tài khoản riêng.
     */
    private void validateMemberEligibility(Council council, User user, CouncilRole role) {
        // chỉ giảng viên đang hoạt động; tài khoản chỉ có vai trò quản trị thì không
        // (người lập hội đồng vẫn được ngồi — quyết định 2026-12-14)
        String creator =
                council.getCreatedBy() != null
                        ? council.getCreatedBy()
                        : org.springframework.security.core.context.SecurityContextHolder
                                                .getContext()
                                                .getAuthentication()
                                        == null
                                ? null
                                : org.springframework.security.core.context.SecurityContextHolder
                                        .getContext()
                                        .getAuthentication()
                                        .getName();
        String notEligible =
                fit.iuh.innovation.service.council.support.CouncilEligibility.reason(user, creator);
        if (notEligible != null) throw new AppException(ErrorCode.INVALID_REQUEST, notEligible);
        // 0. Mỗi giảng viên chỉ thuộc một hội đồng mỗi cấp trong đợt (khối lượng chấm công bằng)
        if (council.getInnovationRound() != null
                && councilMemberRepository.existsInOtherCouncil(
                        user.getId(),
                        council.getInnovationRound().getId(),
                        council.getReviewCouncilLevelEnum(),
                        council.getId())) {
            throw new AppException(
                    ErrorCode.DUPLICATE_COUNCIL_MEMBER,
                    user.getFullName()
                            + " đã thuộc một hội đồng "
                            + (council.getReviewCouncilLevelEnum() == ReviewCouncilLevelEnum.TRUONG
                                    ? "Trường"
                                    : "Khoa")
                            + " khác của đợt này.");
        }
        // 1. Không trùng vai trò Chủ tịch / Thư ký (mỗi vai trò chỉ 1 người)
        if (role == CouncilRole.CHU_TICH || role == CouncilRole.THU_KY) {
            boolean roleTaken =
                    council.getCouncilMembers().stream().anyMatch(m -> m.getRole() == role);
            if (roleTaken) {
                throw new AppException(ErrorCode.DUPLICATE_ROLE_IN_COUNCIL);
            }
        }

        // 2. Hội đồng cấp Khoa: thành viên phải cùng khoa
        if (council.getReviewCouncilLevelEnum() == ReviewCouncilLevelEnum.KHOA
                && council.getDepartment() != null
                && user.getDepartment() != null
                && !council.getDepartment().getId().equals(user.getDepartment().getId())) {
            throw new AppException(ErrorCode.COUNCIL_MEMBER_DEPARTMENT_MISMATCH);
        }

        // Tác giả vẫn được ngồi hội đồng và chấm bài của mình (chỉ hiện cảnh báo).
    }

    /**
     * Lưu hội đồng, tự sinh lại mã nếu bị trùng do race condition (2 request đồng thời cùng sinh 1
     * mã). Nếu người dùng chỉ định mã riêng thì trả về lỗi COUNCIL_CODE_EXISTED thay vì tự đổi mã.
     */
    private Council saveCouncilWithUniqueCode(
            Council council,
            boolean customCode,
            ReviewCouncilLevelEnum level,
            Department department) {
        int maxAttempts = customCode ? 1 : 3;
        for (int attempt = 0; attempt < maxAttempts; attempt++) {
            try {
                return councilRepository.saveAndFlush(council);
            } catch (DataIntegrityViolationException ex) {
                if (customCode || attempt == maxAttempts - 1) {
                    throw new AppException(ErrorCode.COUNCIL_CODE_EXISTED);
                }
                council.setCode(generateOrValidateCode(null, level, department));
            }
        }
        throw new AppException(ErrorCode.COUNCIL_CODE_EXISTED);
    }

    /**
     * Mã hội đồng: dùng mã người dùng nhập (báo lỗi nếu trùng), hoặc tự sinh {@code HD-<MÃ
     * KHOA>-<năm>-<stt>} / {@code HD-TRUONG-<năm>-<stt>}.
     */
    private String generateOrValidateCode(
            String requestedCode, ReviewCouncilLevelEnum level, Department department) {
        if (StringUtils.hasText(requestedCode)) {
            if (councilRepository.existsByCode(requestedCode)) {
                throw new AppException(ErrorCode.COUNCIL_CODE_EXISTED);
            }
            return requestedCode;
        }

        String yearStr = String.valueOf(Year.now().getValue());
        String prefix =
                level == ReviewCouncilLevelEnum.KHOA
                        ? "HD-"
                                + (department != null && department.getDepartmentCode() != null
                                        ? department.getDepartmentCode().toUpperCase()
                                        : "KHOA")
                                + "-"
                                + yearStr
                        : "HD-TRUONG-" + yearStr;

        long count = councilRepository.count();
        String candidateCode;
        int stt = (int) count + 1;
        do {
            candidateCode = String.format("%s-%02d", prefix, stt++);
        } while (councilRepository.existsByCode(candidateCode));

        return candidateCode;
    }

    /**
     * Thêm thành viên khi KHỞI TẠO HĐ (createDepartmentCouncil/createSchoolCouncil). Gọi chung
     * validateMemberEligibility với addMember để đồng bộ toàn bộ quy tắc: vai trò HĐ đúng cấp,
     * không trùng Chủ tịch/Thư ký, cùng khoa (HĐ cấp Khoa), không ngồi hai hội đồng cùng cấp.
     */
    private void addMembersToCouncil(
            Council council, List<CouncilMemberCreateRequest> memberRequests) {
        Set<String> processedUserIds = new HashSet<>();
        for (CouncilMemberCreateRequest req : memberRequests) {
            if (processedUserIds.contains(req.userId())) {
                throw new AppException(ErrorCode.DUPLICATE_COUNCIL_MEMBER);
            }
            processedUserIds.add(req.userId());

            User user = loadAssignableUser(req.userId());

            // Kiểm tra trước khi thêm vào set để lần lặp sau thấy được thành viên này
            // (dùng cho rule không trùng vai trò Chủ tịch / Thư ký).
            validateMemberEligibility(council, user, req.role());

            CouncilMember member =
                    CouncilMember.builder().council(council).user(user).role(req.role()).build();

            council.getCouncilMembers().add(member);
        }
    }

    /** User được phép gán vào HĐ: tồn tại và tài khoản không bị khóa/vô hiệu hóa. */
    private User loadAssignableUser(String userId) {
        User user =
                userRepository
                        .findById(userId)
                        .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));
        if (user.isDisabled()) {
            throw new AppException(ErrorCode.COUNCIL_MEMBER_USER_DISABLED);
        }
        return user;
    }

    /** Vi phạm partial unique index "1 Chủ tịch / 1 Thư ký mỗi HĐ" (migration V2_4). */
    private boolean isLeaderRoleViolation(DataIntegrityViolationException ex) {
        String msg = ex.getMostSpecificCause().getMessage();
        return msg != null && msg.contains("uk_council_member_single_leader");
    }

    /** Người dùng đang đăng nhập. */
    private User getCurrentUser() {
        String personalId = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository
                .findByPersonalId(personalId)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));
    }
}
