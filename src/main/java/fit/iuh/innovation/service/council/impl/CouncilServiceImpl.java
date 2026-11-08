package fit.iuh.innovation.service.council.impl;
import fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum;
import fit.iuh.innovation.entity.enums.InnovationStatus;
import fit.iuh.innovation.entity.enums.InnovationRoundStatus;
import fit.iuh.innovation.entity.enums.CouncilStatus;
import fit.iuh.innovation.entity.enums.CouncilRole;
import fit.iuh.shared.entity.Role;
import fit.iuh.shared.entity.Department;
import fit.iuh.shared.entity.User;

import fit.iuh.shared.constant.PredefinedRole;
import fit.iuh.innovation.dto.request.council.*;
import fit.iuh.shared.dto.response.PageResponse;
import fit.iuh.innovation.dto.response.council.*;
import fit.iuh.innovation.entity.*;
import fit.iuh.innovation.entity.enums.*;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.innovation.mapper.CouncilMapper;
import fit.iuh.innovation.repository.council.CouncilInnovationRepository;
import fit.iuh.innovation.repository.council.CouncilMemberRepository;
import fit.iuh.innovation.repository.council.CouncilRepository;
import fit.iuh.innovation.repository.council.ReviewScoreRepository;
import fit.iuh.shared.repository.department.DepartmentRepository;
import fit.iuh.innovation.repository.innovation.InnovationRepository;
import fit.iuh.innovation.repository.innovation.InnovationRoundRepository;
import fit.iuh.shared.repository.user.UserRepository;
import fit.iuh.innovation.service.council.CouncilSchedule;
import fit.iuh.innovation.service.council.CouncilService;
import fit.iuh.innovation.service.innovation.InnovationSchedule;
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

import java.time.Year;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class CouncilServiceImpl implements CouncilService {
    CouncilRepository councilRepository;
    CouncilMemberRepository councilMemberRepository;
    CouncilInnovationRepository councilInnovationRepository;
    ReviewScoreRepository reviewScoreRepository;
    DepartmentRepository departmentRepository;
    UserRepository userRepository;
    InnovationRepository innovationRepository;
    InnovationRoundRepository innovationRoundRepository;
    CouncilMapper councilMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(value = "councils", allEntries = true)
    public CouncilResponse createDepartmentCouncil(CouncilCreateRequest request) {
        if (request.level() != ReviewCouncilLevelEnum.KHOA) {
            throw new AppException(ErrorCode.ROLE_NOT_ALLOWED);
        }

        if (!StringUtils.hasText(request.departmentId())) {
            throw new AppException(ErrorCode.DEPARTMENT_NOT_EXISTED);
        }

        Department department = departmentRepository.findById(request.departmentId())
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
        if (!hasAnyRole(creator, PredefinedRole.QUAN_TRI_VIEN_QLKH_HTQT,
                PredefinedRole.CHU_TICH_HD_TRUONG, PredefinedRole.QUAN_TRI_VIEN_HE_THONG)) {
            throw new AppException(ErrorCode.COUNCIL_MANAGE_DENIED);
        }

        return createCouncil(request, ReviewCouncilLevelEnum.TRUONG, null);
    }

    /**
     * Luồng tạo chung cho HĐ cấp Khoa / Trường (hàm gọi đã kiểm quyền).
     * Thứ tự: đợt hợp lệ -> lịch nằm trong giai đoạn chấm -> cơ cấu thành viên -> từng thành viên -> lưu.
     * Chạy trong transaction của hàm gọi: lỗi ở bất kỳ bước nào đều rollback toàn bộ.
     */
    private CouncilResponse createCouncil(CouncilCreateRequest request, ReviewCouncilLevelEnum level,
                                          Department department) {
        InnovationRound round = innovationRoundRepository.findById(request.roundId())
                .orElseThrow(() -> new AppException(ErrorCode.INNOVATION_ROUND_NOT_FOUND));
        validateRoundForCouncil(round);
        validateFinishAt(request.finishAt());

        CouncilSchedule.Window schedule = CouncilSchedule.resolve(round, level,
                request.startDate(), request.endDate(), request.finishAt(), null, InnovationSchedule.today());

        validateCouncilMembers(request.members());

        String code = generateOrValidateCode(request.code(), level, department);

        Council council = Council.builder()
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

        Council savedCouncil = saveCouncilWithUniqueCode(council, StringUtils.hasText(request.code()),
                level, department);
        return councilMapper.toCouncilResponse(savedCouncil);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(value = "councils", allEntries = true)
    public CouncilResponse updateCouncil(String councilId, CouncilUpdateRequest request) {
        Council council = councilRepository.findDetailById(councilId)
                .orElseThrow(() -> new AppException(ErrorCode.COUNCIL_NOT_EXISTED));
        assertCanManage(council);

        if (council.getStatus() == CouncilStatus.COMPLETED || council.getStatus() == CouncilStatus.CANCELLED) {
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
            council.setStatus(request.status());
        }

        Council savedCouncil = councilRepository.save(council);
        return councilMapper.toCouncilResponse(savedCouncil);
    }

    /**
     * Đổi lịch làm việc: đầu mút không gửi thì giữ giá trị hiện tại, sau đó kiểm lại toàn bộ
     * bất biến với giai đoạn chấm HIỆN TẠI của đợt (đợt có thể đã được sửa sau khi tạo HĐ).
     */
    private void updateCouncilSchedule(Council council, CouncilUpdateRequest request) {
        validateFinishAt(request.finishAt());
        CouncilSchedule.Window schedule = CouncilSchedule.resolve(
                council.getInnovationRound(), council.getReviewCouncilLevelEnum(),
                request.startDate(), request.endDate(), request.finishAt(),
                CouncilSchedule.windowOf(council), InnovationSchedule.today());
        council.setStartDate(schedule.startDate());
        council.setEndDate(schedule.endDate());
        council.setFinishAt(schedule.finishAt());
    }

    @Override
    @Transactional(readOnly = true)
    public CouncilResponse getCouncil(String councilId) {
        Council council = councilRepository.findDetailById(councilId)
                .orElseThrow(() -> new AppException(ErrorCode.COUNCIL_NOT_EXISTED));
        assertCanView(council);
        return councilMapper.toCouncilResponse(council);
    }

    @Override
    @Transactional(readOnly = true)
    @Cacheable(value = "councils", key = "'user:' + (T(org.springframework.security.core.context.SecurityContextHolder).getContext().getAuthentication()?.getName() ?: 'anon') + ':' + (#roundId != null ? #roundId : 'all') + ':' + (#level != null ? #level : 'all') + ':' + (#departmentId != null ? #departmentId : 'all') + ':' + (#status != null ? #status : 'all') + ':' + (#keyword != null ? #keyword : 'all') + ':' + (#active != null ? #active : 'all') + ':' + #pageable.pageNumber + ':' + #pageable.pageSize")
    public PageResponse<CouncilResponse> getCouncils(String level, String departmentId, String roundId, String status, String keyword, Boolean active, Pageable pageable) {
        User currentUser = getCurrentUser();
        boolean viewerIsGlobal = isGlobalUser(currentUser);
        String viewerDepartmentId = currentUser.getDepartment() != null ? currentUser.getDepartment().getId() : "";

        Page<Council> page = councilRepository.searchCouncils(CouncilRepository.escapeLike(keyword), level, departmentId,
                roundId, status, active, viewerIsGlobal ? null : currentUser.getId(),
                viewerIsGlobal ? null : viewerDepartmentId, viewerIsGlobal, pageable);
        List<CouncilResponse> responses = page.getContent().stream()
                .map(councilMapper::toCouncilResponse)
                .toList();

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
        User currentUser = getCurrentUser();
        Page<Council> page = councilRepository.findCouncilsByUserId(currentUser.getId(), pageable);
        List<CouncilResponse> responses = page.getContent().stream()
                .map(councilMapper::toCouncilResponse)
                .toList();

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
        Council council = councilRepository.findDetailById(councilId)
                .orElseThrow(() -> new AppException(ErrorCode.COUNCIL_NOT_EXISTED));
        assertCanManage(council);

        if (council.getStatus() == CouncilStatus.COMPLETED || council.getStatus() == CouncilStatus.CANCELLED) {
            throw new AppException(ErrorCode.COUNCIL_COMPLETED_CANNOT_MODIFY);
        }

        User user = loadAssignableUser(request.userId());

        if (councilMemberRepository.existsByCouncil_IdAndUser_Id(councilId, user.getId())) {
            throw new AppException(ErrorCode.DUPLICATE_COUNCIL_MEMBER);
        }

        validateMemberEligibility(council, user, request.role());

        // Vai trò trong HĐ chỉ nằm ở CouncilMember.role, KHÔNG thay đổi user.roles (global authority).
        CouncilMember member = CouncilMember.builder()
                .council(council)
                .user(user)
                .role(request.role())
                .build();

        council.getCouncilMembers().add(member);
        try {
            // flush ngay để vi phạm unique (2 request đồng thời) nổ ra tại đây, trong try
            councilMemberRepository.saveAndFlush(member);
        } catch (DataIntegrityViolationException ex) {
            throw new AppException(isLeaderRoleViolation(ex)
                    ? ErrorCode.DUPLICATE_ROLE_IN_COUNCIL
                    : ErrorCode.DUPLICATE_COUNCIL_MEMBER);
        }

        Council updated = councilRepository.save(council);
        return councilMapper.toCouncilResponse(updated);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(value = "councils", allEntries = true)
    public CouncilResponse removeMember(String councilId, String userId) {
        Council council = councilRepository.findDetailById(councilId)
                .orElseThrow(() -> new AppException(ErrorCode.COUNCIL_NOT_EXISTED));
        assertCanManage(council);

        if (council.getStatus() == CouncilStatus.COMPLETED || council.getStatus() == CouncilStatus.CANCELLED) {
            throw new AppException(ErrorCode.COUNCIL_COMPLETED_CANNOT_MODIFY);
        }

        CouncilMember member = councilMemberRepository.findByCouncil_IdAndUser_Id(councilId, userId)
                .orElseThrow(() -> new AppException(ErrorCode.COUNCIL_MEMBER_NOT_EXISTED));

        // Không gỡ thành viên khi người đó đã chấm điểm (tránh mất dữ liệu do orphanRemoval)
        if (reviewScoreRepository.existsByCouncilMember_Id(member.getId())) {
            throw new AppException(ErrorCode.COUNCIL_MEMBER_HAS_SCORES);
        }

        council.getCouncilMembers().remove(member);
        councilMemberRepository.delete(member);

        validateCouncilMembersList(new ArrayList<>(council.getCouncilMembers()));

        Council updated = councilRepository.save(council);
        return councilMapper.toCouncilResponse(updated);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(value = "councils", allEntries = true)
    public List<CouncilInnovationResponse> assignInnovationsToCouncil(String councilId, CouncilAssignInnovationRequest request) {
        Council council = councilRepository.findDetailById(councilId)
                .orElseThrow(() -> new AppException(ErrorCode.COUNCIL_NOT_EXISTED));
        assertCanManage(council);

        if (council.getStatus() == CouncilStatus.COMPLETED || council.getStatus() == CouncilStatus.CANCELLED) {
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

        // 1. Validate Innovation status, round, department matching
        for (Innovation innovation : innovations) {
            if (councilInnovationRepository.existsByCouncil_IdAndInnovation_Id(councilId, innovation.getId())) {
                throw new AppException(ErrorCode.COUNCIL_INNOVATION_ALREADY_ASSIGNED);
            }

            // Chống phân công cùng một sáng kiến vào nhiều hội đồng khác nhau cùng cấp, cùng đợt
            if (councilInnovationRepository.existsElsewhere(innovation.getId(),
                    council.getReviewCouncilLevelEnum(),
                    council.getInnovationRound() != null ? council.getInnovationRound().getId() : null,
                    councilId)) {
                throw new AppException(ErrorCode.COUNCIL_INNOVATION_ASSIGNED_ELSEWHERE);
            }

            if (council.getInnovationRound() == null || innovation.getInnovationRound() == null
                    || !council.getInnovationRound().getId().equals(innovation.getInnovationRound().getId())) {
                throw new AppException(ErrorCode.INVALID_INNOVATION_ROUND);
            }

            if (council.getReviewCouncilLevelEnum() == ReviewCouncilLevelEnum.KHOA) {
                if (innovation.getStatus() != InnovationStatus.SUBMITTED) {
                    throw new AppException(ErrorCode.INVALID_INNOVATION_STATUS);
                }
                if (council.getDepartment() != null && innovation.getUser() != null && innovation.getUser().getDepartment() != null) {
                    if (!council.getDepartment().getId().equals(innovation.getUser().getDepartment().getId())) {
                        throw new AppException(ErrorCode.INVALID_INNOVATION_DEPARTMENT);
                    }
                }
            } else if (council.getReviewCouncilLevelEnum() == ReviewCouncilLevelEnum.TRUONG) {
                if (innovation.getStatus() != InnovationStatus.KHOA_APPROVED && innovation.getStatus() != InnovationStatus.PENDING_TRUONG_REVIEW) {
                    throw new AppException(ErrorCode.INVALID_INNOVATION_STATUS);
                }
            }
        }

        // 2. Validate Conflict of Interest (Ràng buộc Xung đột Lợi ích)
        validateConflictOfInterest(council, innovations);

        User currentUser = getCurrentUser();
        List<CouncilInnovation> assignedInnovations = new ArrayList<>();

        for (Innovation innovation : innovations) {
            CouncilInnovation councilInnovation = CouncilInnovation.builder()
                    .council(council)
                    .innovation(innovation)
                    .assignedAt(new Date())
                    .assignedBy(currentUser.getPersonalId())
                    .build();

            assignedInnovations.add(councilInnovation);

            // State machine status transition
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
        List<CouncilInnovation> savedAssignments = councilInnovationRepository.saveAll(assignedInnovations);

        return savedAssignments.stream()
                .map(councilMapper::toCouncilInnovationResponse)
                .toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(value = "councils", allEntries = true)
    public void removeInnovationFromCouncil(String councilId, String innovationId) {
        Council council = councilRepository.findById(councilId)
                .orElseThrow(() -> new AppException(ErrorCode.COUNCIL_NOT_EXISTED));
        assertCanManage(council);

        if (council.getStatus() == CouncilStatus.COMPLETED) {
            throw new AppException(ErrorCode.COUNCIL_COMPLETED_CANNOT_MODIFY);
        }

        CouncilInnovation councilInnovation = councilInnovationRepository.findByCouncil_IdAndInnovation_Id(councilId, innovationId)
                .orElseThrow(() -> new AppException(ErrorCode.INNOVATION_NOT_ASSIGNED_TO_COUNCIL));

        Innovation innovation = councilInnovation.getInnovation();

        reviewScoreRepository.deleteByCouncilMember_Council_IdAndInnovation_Id(councilId, innovationId);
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
    public PageResponse<CouncilInnovationResponse> getCouncilInnovations(String councilId, Pageable pageable, String keyword) {
        Council council = councilRepository.findById(councilId)
                .orElseThrow(() -> new AppException(ErrorCode.COUNCIL_NOT_EXISTED));
        assertCanView(council);

        Page<CouncilInnovation> page = councilInnovationRepository.searchByCouncilId(councilId, sanitizeKeyword(keyword), pageable);

        // Batch load điểm của cả hội đồng (1 query) thay vì N+1 theo từng dòng
        Map<String, List<ReviewScore>> scoresByInnovation = reviewScoreRepository.findByCouncilMember_Council_Id(councilId).stream()
                .filter(s -> s.getInnovation() != null && s.getActualScore() != null)
                .collect(Collectors.groupingBy(s -> s.getInnovation().getId()));

        List<CouncilInnovationResponse> responses = page.getContent().stream()
                .map(ci -> {
                    CouncilInnovationResponse resp = councilMapper.toCouncilInnovationResponse(ci);
                    List<ReviewScore> scores = scoresByInnovation.getOrDefault(resp.innovationId(), List.of());
                    double avgScore = scores.isEmpty() ? 0.0 : scores.stream()
                            .mapToInt(ReviewScore::getActualScore)
                            .average().orElse(0.0);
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
                            (long) scores.size()
                    );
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
    public List<CouncilResultResponse> getCouncilResults(String councilId) {
        Council council = councilRepository.findById(councilId)
                .orElseThrow(() -> new AppException(ErrorCode.COUNCIL_NOT_EXISTED));
        assertCanView(council);

        // Chỉ tính điểm của những sáng kiến thực sự được phân công vào hội đồng này
        Set<String> assignedInnovationIds = councilInnovationRepository.findByCouncil_Id(councilId).stream()
                .map(ci -> ci.getInnovation().getId())
                .collect(Collectors.toSet());

        List<ReviewScore> scores = reviewScoreRepository.findByCouncilMember_Council_Id(councilId).stream()
                .filter(s -> s.getInnovation() != null && assignedInnovationIds.contains(s.getInnovation().getId()))
                .toList();

        Map<String, List<ReviewScore>> groupedByInnovation = scores.stream()
                .collect(Collectors.groupingBy(score -> score.getInnovation().getId()));

        return groupedByInnovation.entrySet().stream()
                .map(entry -> {
                    List<ReviewScore> innovationScores = entry.getValue();
                    Innovation innovation = innovationScores.getFirst().getInnovation();
                    int totalScore = innovationScores.stream()
                            .map(ReviewScore::getActualScore)
                            .filter(Objects::nonNull)
                            .mapToInt(Integer::intValue)
                            .sum();
                    long count = innovationScores.stream().filter(s -> s.getActualScore() != null).count();
                    double average = count == 0 ? 0D : (double) totalScore / count;
                    return new CouncilResultResponse(
                            innovation.getId(),
                            innovation.getInnovationName(),
                            average,
                            count,
                            totalScore
                    );
                })
                .sorted(Comparator.comparing(CouncilResultResponse::innovationName, Comparator.nullsLast(String::compareToIgnoreCase)))
                .toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public CouncilScoreResponse scoreInnovation(String councilId, String innovationId, CouncilScoreRequest request) {
        Council council = councilRepository.findById(councilId)
                .orElseThrow(() -> new AppException(ErrorCode.COUNCIL_NOT_EXISTED));

        if (council.getStatus() == CouncilStatus.COMPLETED || council.getStatus() == CouncilStatus.CANCELLED) {
            throw new AppException(ErrorCode.COUNCIL_COMPLETED_CANNOT_MODIFY);
        }

        Innovation innovation = innovationRepository.findById(innovationId)
                .orElseThrow(() -> new AppException(ErrorCode.INNOVATION_NOT_EXISTED));

        if (!councilInnovationRepository.existsByCouncil_IdAndInnovation_Id(councilId, innovationId)) {
            throw new AppException(ErrorCode.INNOVATION_NOT_ASSIGNED_TO_COUNCIL);
        }

        if (request.actualScore() < 0 || request.actualScore() > 100) {
            throw new AppException(ErrorCode.SCORE_OUT_OF_RANGE);
        }

        User currentUser = getCurrentUser();
        CouncilMember councilMember = councilMemberRepository.findByCouncil_IdAndUser_Id(councilId, currentUser.getId())
                .orElseThrow(() -> new AppException(ErrorCode.COUNCIL_MEMBER_NOT_EXISTED));

        if (reviewScoreRepository.existsByCouncilMember_IdAndInnovation_Id(councilMember.getId(), innovationId)) {
            throw new AppException(ErrorCode.INNOVATION_ALREADY_SCORING);
        }

        InnovationSchedule.requireScoring(council.getInnovationRound(), council.getReviewCouncilLevelEnum(), InnovationSchedule.today());
        CouncilSchedule.requireWorkingDay(council, InnovationSchedule.today());

        ReviewScore reviewScore = ReviewScore.builder()
                .content(request.content())
                .actualScore(request.actualScore())
                .scoreLevel(request.scoreLevel())
                .innovation(innovation)
                .councilMember(councilMember)
                .createdAt(new Date())
                .updatedAt(new Date())
                .createdBy(currentUser.getPersonalId())
                .updatedBy(currentUser.getPersonalId())
                .build();

        ReviewScore saved = reviewScoreRepository.save(reviewScore);

        return new CouncilScoreResponse(
                saved.getId(),
                innovation.getId(),
                innovation.getInnovationName(),
                councilMember.getId(),
                councilMember.getUser().getFullName(),
                saved.getActualScore(),
                saved.getScoreLevel(),
                saved.getContent(),
                saved.getCreatedAt()
        );
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(value = "councils", allEntries = true)
    public CouncilResponse completeCouncil(String councilId) {
        Council council = councilRepository.findDetailById(councilId)
                .orElseThrow(() -> new AppException(ErrorCode.COUNCIL_NOT_EXISTED));
        assertCanManage(council);

        if (council.getStatus() == CouncilStatus.CANCELLED) {
            throw new AppException(ErrorCode.COUNCIL_STATUS_INVALID);
        }
        if (council.getStatus() == CouncilStatus.COMPLETED) {
            throw new AppException(ErrorCode.COUNCIL_STATUS_TRANSITION_INVALID);
        }

        List<CouncilInnovation> assignments = councilInnovationRepository.findByCouncil_Id(councilId);
        if (assignments.isEmpty()) {
            throw new AppException(ErrorCode.COUNCIL_HAS_NO_INNOVATION);
        }

        int memberCount = council.getCouncilMembers().size();
        for (CouncilInnovation ci : assignments) {
            long scoredCount = reviewScoreRepository
                    .countByCouncilMember_Council_IdAndInnovation_Id(councilId, ci.getInnovation().getId());
            if (scoredCount < memberCount) {
                throw new AppException(ErrorCode.COUNCIL_INNOVATION_NOT_ALL_SCORED);
            }
        }

        council.setStatus(CouncilStatus.COMPLETED);
        Council saved = councilRepository.save(council);
        return councilMapper.toCouncilResponse(saved);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public CouncilDecisionResponse decideInnovation(String councilId, String innovationId, CouncilDecisionRequest request) {
        Council council = councilRepository.findById(councilId)
                .orElseThrow(() -> new AppException(ErrorCode.COUNCIL_NOT_EXISTED));
        assertCanManage(council);

        if (council.getStatus() != CouncilStatus.COMPLETED) {
            throw new AppException(ErrorCode.COUNCIL_NOT_COMPLETED);
        }

        councilInnovationRepository.findByCouncil_IdAndInnovation_Id(councilId, innovationId)
                .orElseThrow(() -> new AppException(ErrorCode.INNOVATION_NOT_ASSIGNED_TO_COUNCIL));

        Innovation innovation = innovationRepository.findById(innovationId)
                .orElseThrow(() -> new AppException(ErrorCode.INNOVATION_NOT_EXISTED));

        boolean approved = "APPROVED".equalsIgnoreCase(request.decision());
        InnovationStatus newStatus;

        if (council.getReviewCouncilLevelEnum() == ReviewCouncilLevelEnum.KHOA) {
            if (innovation.getStatus() != InnovationStatus.PENDING_KHOA_REVIEW) {
                throw new AppException(ErrorCode.INNOVATION_ALREADY_DECIDED);
            }
            newStatus = approved ? InnovationStatus.KHOA_APPROVED : InnovationStatus.KHOA_REJECTED;
        } else {
            if (innovation.getStatus() != InnovationStatus.PENDING_TRUONG_REVIEW) {
                throw new AppException(ErrorCode.INNOVATION_ALREADY_DECIDED);
            }
            newStatus = approved ? InnovationStatus.TRUONG_APPROVED : InnovationStatus.TRUONG_REJECTED;
        }

        innovation.setStatus(newStatus);
        innovationRepository.save(innovation);

        return new CouncilDecisionResponse(
                councilId,
                innovation.getId(),
                innovation.getInnovationName(),
                approved ? "APPROVED" : "REJECTED",
                newStatus,
                new Date()
        );
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public CouncilScoreResponse updateScore(String councilId, String innovationId, String scoreId, CouncilScoreRequest request) {
        ReviewScore score = loadScoreInCouncil(councilId, innovationId, scoreId);

        if (request.actualScore() < 0 || request.actualScore() > 100) {
            throw new AppException(ErrorCode.SCORE_OUT_OF_RANGE);
        }

        User currentUser = getCurrentUser();
        // Chỉ chủ điểm được sửa phiếu của mình
        if (!currentUser.getId().equals(score.getCouncilMember().getUser().getId())) {
            throw new AppException(ErrorCode.SCORE_ACCESS_DENIED);
        }

        score.setActualScore(request.actualScore());
        score.setScoreLevel(request.scoreLevel());
        score.setContent(request.content());
        score.setUpdatedAt(new Date());
        score.setUpdatedBy(currentUser.getPersonalId());

        ReviewScore saved = reviewScoreRepository.save(score);
        return toScoreResponse(saved);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteScore(String councilId, String innovationId, String scoreId) {
        ReviewScore score = loadScoreInCouncil(councilId, innovationId, scoreId);

        User currentUser = getCurrentUser();
        boolean isOwner = currentUser.getId().equals(score.getCouncilMember().getUser().getId());
        boolean isSecretaryOrChair = councilMemberRepository
                .findByCouncil_IdAndUser_Id(councilId, currentUser.getId())
                .map(m -> m.getRole() == CouncilRole.THU_KY || m.getRole() == CouncilRole.CHU_TICH)
                .orElse(false);

        if (!isOwner && !isSecretaryOrChair) {
            throw new AppException(ErrorCode.SCORE_ACCESS_DENIED);
        }

        reviewScoreRepository.delete(score);
    }

    @Override
    @Transactional(readOnly = true)
    public List<CouncilScoreResponse> getInnovationScores(String councilId, String innovationId) {
        Council council = councilRepository.findById(councilId)
                .orElseThrow(() -> new AppException(ErrorCode.COUNCIL_NOT_EXISTED));
        assertCanView(council);

        councilInnovationRepository.findByCouncil_IdAndInnovation_Id(councilId, innovationId)
                .orElseThrow(() -> new AppException(ErrorCode.INNOVATION_NOT_ASSIGNED_TO_COUNCIL));

        return reviewScoreRepository.findByCouncilMember_Council_IdAndInnovation_Id(councilId, innovationId).stream()
                .map(this::toScoreResponse)
                .toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(value = "councils", allEntries = true)
    public CouncilResponse deleteCouncil(String councilId) {
        Council council = councilRepository.findDetailById(councilId)
                .orElseThrow(() -> new AppException(ErrorCode.COUNCIL_NOT_EXISTED));
        assertCanManage(council);

        // Soft delete: chuyển sang CANCELLED, giữ nguyên toàn bộ thành viên / phân công / điểm
        if (council.getStatus() == CouncilStatus.CANCELLED) {
            throw new AppException(ErrorCode.COUNCIL_STATUS_TRANSITION_INVALID);
        }
        assertStatusTransition(council.getStatus(), CouncilStatus.CANCELLED);
        council.setStatus(CouncilStatus.CANCELLED);

        Council saved = councilRepository.save(council);
        return councilMapper.toCouncilResponse(saved);
    }

    // ── Helper Methods ─────────────────────────────────────────────────────────

    private boolean hasAnyRole(User user, String... roleNames) {
        if (user == null || user.getRoles() == null) {
            return false;
        }
        Set<String> allowed = new HashSet<>(Arrays.asList(roleNames));
        return user.getRoles().stream()
                .anyMatch(r -> r.getName() != null && allowed.contains(r.getName()));
    }

    /** Quản trị hệ thống / QLKH-HTQT: quyền toàn hệ thống, bỏ qua scope khoa. */
    private boolean isGlobalUser(User user) {
        return hasAnyRole(user, PredefinedRole.QUAN_TRI_VIEN_HE_THONG, PredefinedRole.QUAN_TRI_VIEN_QLKH_HTQT);
    }

    private boolean sameDepartment(Council council, User user) {
        return council.getDepartment() != null
                && user.getDepartment() != null
                && council.getDepartment().getId().equals(user.getDepartment().getId());
    }

    /**
     * Chống IDOR - quyền XEM hội đồng:
     *   - Global (QTV hệ thống / QLKH-HTQT): cho qua;
     *   - Hội đồng cấp Trường: mọi user có vai trò hội đồng đều xem được
     *     (vai trò đã được kiểm ở @PreAuthorize của controller);
     *   - Hội đồng cấp Khoa: phải là thành viên HĐ hoặc cùng khoa.
     */
    private void assertCanView(Council council) {
        User currentUser = getCurrentUser();
        if (isGlobalUser(currentUser)) {
            return;
        }
        if (council.getReviewCouncilLevelEnum() == ReviewCouncilLevelEnum.TRUONG) {
            return;
        }
        if (councilMemberRepository.existsByCouncil_IdAndUser_Id(council.getId(), currentUser.getId())) {
            return;
        }
        if (sameDepartment(council, currentUser)) {
            return;
        }
        throw new AppException(ErrorCode.COUNCIL_ACCESS_DENIED);
    }

    /**
     * Chống IDOR - quyền QUẢN LÝ (ghi) hội đồng:
     *   - Global: cho qua;
     *   - Cấp Trường: chỉ Chủ tịch HĐ Trường (+ global);
     *   - Cấp Khoa: TRUONG_KHOA / QUAN_TRI_VIEN_KHOA và phải cùng khoa với HĐ.
     */
    private void assertCanManage(Council council) {
        User currentUser = getCurrentUser();
        if (isGlobalUser(currentUser)) {
            return;
        }
        if (council.getReviewCouncilLevelEnum() == ReviewCouncilLevelEnum.TRUONG) {
            if (hasAnyRole(currentUser, PredefinedRole.CHU_TICH_HD_TRUONG)) {
                return;
            }
            throw new AppException(ErrorCode.COUNCIL_MANAGE_DENIED);
        }
        if (!hasAnyRole(currentUser, PredefinedRole.TRUONG_KHOA, PredefinedRole.QUAN_TRI_VIEN_KHOA)) {
            throw new AppException(ErrorCode.COUNCIL_MANAGE_DENIED);
        }
        if (sameDepartment(council, currentUser)) {
            return;
        }
        throw new AppException(ErrorCode.COUNCIL_MANAGE_DENIED);
    }

    /**
     * Tải phiếu chấm và xác minh: hội đồng tồn tại, chưa kết thúc,
     * phiếu thuộc đúng hội đồng + đúng sáng kiến.
     */
    private ReviewScore loadScoreInCouncil(String councilId, String innovationId, String scoreId) {
        Council council = councilRepository.findById(councilId)
                .orElseThrow(() -> new AppException(ErrorCode.COUNCIL_NOT_EXISTED));

        if (council.getStatus() == CouncilStatus.COMPLETED || council.getStatus() == CouncilStatus.CANCELLED) {
            throw new AppException(ErrorCode.COUNCIL_COMPLETED_CANNOT_MODIFY);
        }

        councilInnovationRepository.findByCouncil_IdAndInnovation_Id(councilId, innovationId)
                .orElseThrow(() -> new AppException(ErrorCode.INNOVATION_NOT_ASSIGNED_TO_COUNCIL));

        ReviewScore score = reviewScoreRepository.findById(scoreId)
                .orElseThrow(() -> new AppException(ErrorCode.SCORE_NOT_EXISTED));

        boolean belongs = score.getInnovation() != null
                && innovationId.equals(score.getInnovation().getId())
                && score.getCouncilMember() != null
                && score.getCouncilMember().getCouncil() != null
                && councilId.equals(score.getCouncilMember().getCouncil().getId());
        if (!belongs) {
            throw new AppException(ErrorCode.SCORE_NOT_EXISTED);
        }
        InnovationSchedule.requireScoring(council.getInnovationRound(), council.getReviewCouncilLevelEnum(), InnovationSchedule.today());
        CouncilSchedule.requireWorkingDay(council, InnovationSchedule.today());
        return score;
    }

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
                score.getCreatedAt()
        );
    }

    /**
     * State machine cho trạng thái Hội đồng:
     *   NEW → IN_PROGRESS → COMPLETED
     *   NEW/IN_PROGRESS → CANCELLED (hủy)
     *   COMPLETED, CANCELLED là trạng thái kết thúc (không chuyển tiếp)
     */
    private void assertStatusTransition(CouncilStatus from, CouncilStatus to) {
        boolean allowed = switch (from) {
            case NEW -> to == CouncilStatus.IN_PROGRESS || to == CouncilStatus.CANCELLED;
            case IN_PROGRESS -> to == CouncilStatus.COMPLETED
                    || to == CouncilStatus.CANCELLED
                    || to == CouncilStatus.NEW;
            case COMPLETED, CANCELLED -> false;
        };
        if (!allowed) {
            throw new AppException(ErrorCode.COUNCIL_STATUS_TRANSITION_INVALID);
        }
    }

    private void validateRoundForCouncil(InnovationRound round) {
        InnovationRoundStatus status = round.getInnovationRoundStatus();
        if (status == InnovationRoundStatus.CANCELLED
                || status == InnovationRoundStatus.COMPLETED
                || status == InnovationRoundStatus.INACTIVE) {
            throw new AppException(ErrorCode.INNOVATION_ROUND_NOT_ACTIVE);
        }
        if (round.getEndDate() != null && round.getEndDate().before(new Date())) {
            throw new AppException(ErrorCode.INNOVATION_ROUND_NOT_ACTIVE);
        }
    }

    private void validateFinishAt(Date finishAt) {
        if (finishAt != null && finishAt.before(new Date())) {
            throw new AppException(ErrorCode.COUNCIL_FINISH_AT_INVALID);
        }
    }

    /**
     * Loại ký tự wildcard (%, _, \) khỏi keyword tìm kiếm theo JPQL ILIKE
     * để người dùng không thể dùng làm pattern.
     */
    private String sanitizeKeyword(String keyword) {
        if (!StringUtils.hasText(keyword)) {
            return null;
        }
        return keyword.replace("%", "").replace("_", "").replace("\\", "").trim();
    }

    private void validateCouncilMembers(List<CouncilMemberCreateRequest> memberRequests) {
        if (memberRequests == null || memberRequests.size() < 3) {
            throw new AppException(ErrorCode.COUNCIL_MEMBER_INVALID);
        }

        boolean hasChairperson = memberRequests.stream().anyMatch(m -> m.role() == CouncilRole.CHU_TICH);
        boolean hasSecretary = memberRequests.stream().anyMatch(m -> m.role() == CouncilRole.THU_KY);
        boolean hasMember = memberRequests.stream().anyMatch(m -> m.role() == CouncilRole.UY_VIEN);

        if (!hasChairperson || !hasSecretary || !hasMember) {
            throw new AppException(ErrorCode.COUNCIL_MEMBER_INVALID);
        }
    }

    private void validateCouncilMembersList(List<CouncilMember> members) {
        if (members == null || members.size() < 3) {
            throw new AppException(ErrorCode.COUNCIL_MEMBER_INVALID);
        }

        boolean hasChairperson = members.stream().anyMatch(m -> m.getRole() == CouncilRole.CHU_TICH);
        boolean hasSecretary = members.stream().anyMatch(m -> m.getRole() == CouncilRole.THU_KY);
        boolean hasMember = members.stream().anyMatch(m -> m.getRole() == CouncilRole.UY_VIEN);

        if (!hasChairperson || !hasSecretary || !hasMember) {
            throw new AppException(ErrorCode.COUNCIL_MEMBER_INVALID);
        }
    }

    /**
     * Ràng buộc nghiệp vụ khi gán 1 user vào 1 HĐ cụ thể.
     * KHÔNG yêu cầu user có sẵn global role hội đồng (TV_HOI_DONG, ...): vai trò trong HĐ
     * (Chủ tịch/Thư ký/Ủy viên) được xác định theo ngữ cảnh phân công qua CouncilMember.role.
     */
    private void validateMemberEligibility(Council council, User user, CouncilRole role) {
        // 1. Không trùng vai trò Chủ tịch / Thư ký (mỗi vai trò chỉ 1 người)
        if (role == CouncilRole.CHU_TICH || role == CouncilRole.THU_KY) {
            boolean roleTaken = council.getCouncilMembers().stream()
                    .anyMatch(m -> m.getRole() == role);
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

        // 3. COI: không được thêm giảng viên là tác giả/đồng tác giả của sáng kiến đã phân công
        Set<String> assignedInnovationIds = council.getCouncilInnovations().stream()
                .map(ci -> ci.getInnovation().getId())
                .collect(Collectors.toSet());
        if (!assignedInnovationIds.isEmpty()) {
            for (String innovationId : assignedInnovationIds) {
                Innovation innovation = innovationRepository.findById(innovationId)
                        .orElse(null);
                if (innovation == null) {
                    continue;
                }
                boolean isAuthor = innovation.getUser() != null && innovation.getUser().getId().equals(user.getId());
                boolean isCoAuthor = innovation.getCoInnovation() != null && innovation.getCoInnovation().stream()
                        .anyMatch(c -> c.getUser() != null && c.getUser().getId().equals(user.getId()));
                if (isAuthor || isCoAuthor) {
                    throw new AppException(ErrorCode.CONFLICT_OF_INTEREST);
                }
            }
        }
    }

    private void validateConflictOfInterest(Council council, List<Innovation> innovations) {
        Set<String> memberUserIds = council.getCouncilMembers().stream()
                .map(m -> m.getUser().getId())
                .collect(Collectors.toSet());

        Set<String> memberPersonalIds = council.getCouncilMembers().stream()
                .map(m -> m.getUser().getPersonalId())
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        for (Innovation innovation : innovations) {
            // Check main author
            User mainAuthor = innovation.getUser();
            if (mainAuthor != null) {
                if (memberUserIds.contains(mainAuthor.getId()) || memberPersonalIds.contains(mainAuthor.getPersonalId())) {
                    throw new AppException(ErrorCode.CONFLICT_OF_INTEREST);
                }
            } else if (innovation.getCreatedBy() != null && memberPersonalIds.contains(innovation.getCreatedBy())) {
                throw new AppException(ErrorCode.CONFLICT_OF_INTEREST);
            }

            // Check co-authors
            if (innovation.getCoInnovation() != null) {
                for (CoInnovation coAuthor : innovation.getCoInnovation()) {
                    if (coAuthor.getUser() != null && memberUserIds.contains(coAuthor.getUser().getId())) {
                        throw new AppException(ErrorCode.CONFLICT_OF_INTEREST);
                    }
                }
            }
        }
    }

    /**
     * Lưu hội đồng, tự sinh lại mã nếu bị trùng do race condition
     * (2 request đồng thời cùng sinh 1 mã). Nếu người dùng chỉ định mã riêng
     * thì trả về lỗi COUNCIL_CODE_EXISTED thay vì tự đổi mã.
     */
    private Council saveCouncilWithUniqueCode(Council council, boolean customCode,
                                              ReviewCouncilLevelEnum level, Department department) {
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

    private String generateOrValidateCode(String requestedCode, ReviewCouncilLevelEnum level, Department department) {
        if (StringUtils.hasText(requestedCode)) {
            if (councilRepository.existsByCode(requestedCode)) {
                throw new AppException(ErrorCode.COUNCIL_CODE_EXISTED);
            }
            return requestedCode;
        }

        String yearStr = String.valueOf(Year.now().getValue());
        String prefix = level == ReviewCouncilLevelEnum.KHOA
                ? "HD-" + (department != null && department.getDepartmentCode() != null ? department.getDepartmentCode().toUpperCase() : "KHOA") + "-" + yearStr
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
     * Thêm thành viên khi KHỞI TÁO HĐ (createDepartmentCouncil/createSchoolCouncil).
     * Gọi chung validateMemberEligibility với addMember để đồng bộ toàn bộ quy tắc:
     * vai trò HĐ đúng cấp, không trùng Chủ tịch/Thư ký, cùng khoa (HĐ cấp Khoa),
     * chống xung đột lợi ích (COI).
     */
    private void addMembersToCouncil(Council council, List<CouncilMemberCreateRequest> memberRequests) {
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

            CouncilMember member = CouncilMember.builder()
                    .council(council)
                    .user(user)
                    .role(req.role())
                    .build();

            council.getCouncilMembers().add(member);
        }
    }

    /** User được phép gán vào HĐ: tồn tại và tài khoản không bị khóa/vô hiệu hóa. */
    private User loadAssignableUser(String userId) {
        User user = userRepository.findById(userId)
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

    private User getCurrentUser() {
        String personalId = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByPersonalId(personalId)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));
    }
}
