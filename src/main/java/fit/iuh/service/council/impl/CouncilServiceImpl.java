package fit.iuh.service.council.impl;

import fit.iuh.constant.PredefinedRole;
import fit.iuh.dto.request.council.CouncilCreateRequest;
import fit.iuh.dto.request.council.CouncilMemberRequest;
import fit.iuh.dto.request.council.CouncilScoreRequest;
import fit.iuh.dto.request.council.CouncilUpdateRequest;
import fit.iuh.dto.response.PageResponse;
import fit.iuh.dto.response.council.CouncilInnovationResponse;
import fit.iuh.dto.response.council.CouncilMemberResponse;
import fit.iuh.dto.response.council.CouncilResponse;
import fit.iuh.dto.response.council.CouncilResultResponse;
import fit.iuh.dto.response.council.CouncilScoreResponse;
import fit.iuh.entity.*;
import fit.iuh.entity.enums.InnovationStatus;
import fit.iuh.entity.enums.ReviewCouncilLevelEnum;
import fit.iuh.exception.AppException;
import fit.iuh.exception.ErrorCode;
import fit.iuh.repository.council.CouncilMemberRepository;
import fit.iuh.repository.council.CouncilRepository;
import fit.iuh.repository.council.ReviewScoreRepository;
import fit.iuh.repository.department.DepartmentRepository;
import fit.iuh.repository.innovation.InnovationRepository;
import fit.iuh.repository.innovation.InnovationRoundRepository;
import fit.iuh.repository.user.UserRepository;
import fit.iuh.service.cache.RedisJsonCacheService;
import fit.iuh.service.council.CouncilService;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tools.jackson.databind.JsonNode;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class CouncilServiceImpl implements CouncilService {
    CouncilRepository councilRepository;
    CouncilMemberRepository councilMemberRepository;
    ReviewScoreRepository reviewScoreRepository;
    DepartmentRepository departmentRepository;
    UserRepository userRepository;
    InnovationRepository innovationRepository;
    InnovationRoundRepository innovationRoundRepository;
    RedisJsonCacheService cacheService;

    @Override
    @Transactional
    public CouncilResponse createDepartmentCouncil(CouncilCreateRequest request) {
        ensureInnovationRoundActive();
        validateCurrentUserHasRole(PredefinedRole.TRUONG_KHOA);
        if (request.departmentId() == null || request.departmentId().isBlank()) {
            throw new AppException(ErrorCode.DEPARTMENT_NOT_EXISTED);
        }

        Department department = departmentRepository.findById(request.departmentId())
                .orElseThrow(() -> new AppException(ErrorCode.DEPARTMENT_NOT_EXISTED));

        if (!councilRepository.findByReviewCouncilLevelEnumAndDepartment_Id(ReviewCouncilLevelEnum.KHOA, department.getId()).isEmpty()) {
            throw new AppException(ErrorCode.COUNCIL_EXISTED);
        }

        Council council = buildCouncil(request, ReviewCouncilLevelEnum.KHOA, department);
        addDepartmentDefaultMembers(council, department);
        addExplicitMembers(council, request.memberIds(), ReviewCouncilLevelEnum.KHOA, Set.of(
                PredefinedRole.TV_HOI_DONG,
                PredefinedRole.THU_KY,
                PredefinedRole.TRUONG_KHOA,
                PredefinedRole.QUAN_TRI_VIEN_KHOA
        ));

        CouncilResponse response = toResponse(councilRepository.save(council));
        cacheService.evictByPrefix("councils:list:");
        return response;
    }

    @Override
    @Transactional
    public CouncilResponse createSchoolCouncil(CouncilCreateRequest request) {
        ensureInnovationRoundActive();
        validateCurrentUserHasRole(PredefinedRole.QUAN_TRI_VIEN_QLKH_HTQT);

        if (!councilRepository.findByReviewCouncilLevelEnum(ReviewCouncilLevelEnum.TRUONG).isEmpty()) {
            throw new AppException(ErrorCode.COUNCIL_EXISTED);
        }

        Council council = buildCouncil(request, ReviewCouncilLevelEnum.TRUONG, null);
        addExplicitMembers(council, request.memberIds(), ReviewCouncilLevelEnum.TRUONG, Set.of(
                PredefinedRole.TV_HOI_DONG_TRUONG,
                PredefinedRole.CHU_TICH_HD_TRUONG,
                PredefinedRole.THU_KY,
                PredefinedRole.QUAN_TRI_VIEN_QLKH_HTQT
        ));

        if (StringUtils.hasText(request.chairpersonId())) {
            addSingleMember(council, request.chairpersonId(), ReviewCouncilLevelEnum.TRUONG, PredefinedRole.CHU_TICH_HD_TRUONG);
        }

        if (StringUtils.hasText(request.secretaryId())) {
            addSingleMember(council, request.secretaryId(), ReviewCouncilLevelEnum.TRUONG, PredefinedRole.THU_KY);
        }

        CouncilResponse response = toResponse(councilRepository.save(council));
        cacheService.evictByPrefix("councils:list:");
        return response;
    }

    @Override
    @Transactional
    public CouncilResponse updateCouncil(String councilId, CouncilUpdateRequest request) {
        Council council = councilRepository.findById(councilId)
                .orElseThrow(() -> new AppException(ErrorCode.COUNCIL_NOT_EXISTED));

        council.setName(request.name());
        council.setFinishAt(request.finishAt());

        cacheService.evictByPrefix("council:detail:");
        cacheService.evictByPrefix("councils:list:");
        cacheService.evictByPrefix("council:results:");
        return toResponse(councilRepository.save(council));
    }

    @Override
    @Transactional(readOnly = true)
    public CouncilResponse getCouncil(String councilId) {
        String cacheKey = "council:detail:" + councilId;
        return cacheService.get(cacheKey, CouncilResponse.class)
                .orElseGet(() -> {
                    CouncilResponse response = toResponse(loadCouncil(councilId));
                    cacheService.put(cacheKey, response, Duration.ofMinutes(10));
                    return response;
                });
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<CouncilResponse> getCouncils(String level, String departmentId, String keyword, Boolean active, Pageable pageable) {
        String cacheKey = "councils:list:" + String.valueOf(level) + ":" + String.valueOf(departmentId) + ":" + String.valueOf(keyword) + ":" + String.valueOf(active) + ":" + pageable.getPageNumber() + ":" + pageable.getPageSize();
        return cacheService.getPage(cacheKey, CouncilResponse.class)
                .orElseGet(() -> {
                    var page = councilRepository.searchCouncils(keyword, level, departmentId, active, pageable).map(this::toResponse);
                    PageResponse<CouncilResponse> response = PageResponse.from(page);
                    cacheService.putPage(cacheKey, response, Duration.ofMinutes(10), CouncilResponse.class);
                    return response;
                });
    }

    @Override
    @Transactional
    public CouncilResponse addMember(String councilId, CouncilMemberRequest request) {
        Council council = loadCouncil(councilId);
        addSingleMember(council, request.userId(), council.getReviewCouncilLevelEnum(), (Set<String>) null);
        cacheService.evictByPrefix("council:detail:");
        cacheService.evictByPrefix("councils:list:");
        cacheService.evictByPrefix("council:results:");
        return toResponse(councilRepository.save(council));
    }

    @Override
    @Transactional
    public CouncilResponse removeMember(String councilId, String userId) {
        Council council = loadCouncil(councilId);
        CouncilMember councilMember = councilMemberRepository.findByCouncil_IdAndUser_Id(councilId, userId)
                .orElseThrow(() -> new AppException(ErrorCode.COUNCIL_MEMBER_NOT_EXISTED));

        council.getCouncilMembers().removeIf(member -> member.getId() != null && member.getId().equals(councilMember.getId()));
        councilMemberRepository.delete(councilMember);

        cacheService.evictByPrefix("council:detail:");
        cacheService.evictByPrefix("councils:list:");
        return toResponse(councilRepository.save(council));
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<CouncilInnovationResponse> getCouncilInnovations(String councilId, Pageable pageable, String keyword) {
        loadCouncil(councilId);
        String cacheKey = "council:innovations:" + councilId + ":" + String.valueOf(keyword) + ":" + pageable.getPageNumber() + ":" + pageable.getPageSize();
        return cacheService.getPage(cacheKey, CouncilInnovationResponse.class)
                .orElseGet(() -> {
                    var page = innovationRepository.searchScoredInnovations(keyword, pageable).map(this::toInnovationResponse);
                    PageResponse<CouncilInnovationResponse> response = PageResponse.from(page);
                    cacheService.putPage(cacheKey, response, Duration.ofMinutes(5), CouncilInnovationResponse.class);
                    return response;
                });
    }

    @Override
    @Transactional(readOnly = true)
    public List<CouncilResultResponse> getCouncilResults(String councilId) {
        loadCouncil(councilId);
        String cacheKey = "council:results:" + councilId;
        var cached = cacheService.getPage(cacheKey, CouncilResultResponse.class);
        if (cached.isPresent()) {
            return cached.get().getContent();
        }
        List<ReviewScore> scores = reviewScoreRepository.findByCouncilMember_Council_Id(councilId);

        Map<String, List<ReviewScore>> groupedByInnovation = scores.stream()
                .collect(Collectors.groupingBy(score -> score.getInnovation().getId()));

        List<CouncilResultResponse> response = groupedByInnovation.entrySet().stream()
                .map(entry -> {
                    List<ReviewScore> innovationScores = entry.getValue();
                    Innovation innovation = innovationScores.getFirst().getInnovation();
                    int totalScore = innovationScores.stream()
                            .map(ReviewScore::getActualScore)
                            .filter(score -> score != null)
                            .mapToInt(Integer::intValue)
                            .sum();
                    long count = innovationScores.stream().filter(score -> score.getActualScore() != null).count();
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
            cacheService.putPage(cacheKey, PageResponse.from(new org.springframework.data.domain.PageImpl<>(response)), java.time.Duration.ofMinutes(5), CouncilResultResponse.class);
            return response;
    }

    @Override
    @Transactional
    public CouncilScoreResponse scoreInnovation(String councilId, String innovationId, CouncilScoreRequest request) {
        Council council = loadCouncil(councilId);
        Innovation innovation = innovationRepository.findById(innovationId)
                .orElseThrow(() -> new AppException(ErrorCode.INNOVATION_NOT_EXISTED));

        User currentUser = getCurrentUser();
        CouncilMember councilMember = councilMemberRepository.findByCouncil_IdAndUser_Id(councilId, currentUser.getId())
                .orElseThrow(() -> new AppException(ErrorCode.COUNCIL_MEMBER_NOT_EXISTED));

        if (reviewScoreRepository.existsByCouncilMember_IdAndInnovation_Id(councilMember.getId(), innovationId)) {
            throw new AppException(ErrorCode.INNOVATION_ALREADY_SCORING);
        }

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
        cacheService.evictByPrefix("council:results:");
        cacheService.evictByPrefix("council:innovations:");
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

    private Council loadCouncil(String councilId) {
        return councilRepository.findById(councilId)
                .orElseThrow(() -> new AppException(ErrorCode.COUNCIL_NOT_EXISTED));
    }

    private Council buildCouncil(CouncilCreateRequest request, ReviewCouncilLevelEnum level, Department department) {
        Council council = Council.builder()
                .name(request.name())
                .finishAt(request.finishAt())
                .reviewCouncilLevelEnum(level)
                .department(department)
                .build();

        return council;
    }

    private void addDepartmentDefaultMembers(Council council, Department department) {
        User dean = userRepository.findByDepartment_IdAndRoles_Name(department.getId(), PredefinedRole.TRUONG_KHOA)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));

        addCouncilMember(council, dean);
    }

    private void addExplicitMembers(Council council, List<String> memberIds, ReviewCouncilLevelEnum level, Set<String> allowedRoles) {
        if (memberIds == null || memberIds.isEmpty()) {
            return;
        }

        Set<String> distinctMemberIds = new LinkedHashSet<>(memberIds);
        distinctMemberIds.forEach(memberId -> addSingleMember(council, memberId, level, allowedRoles));
    }

    private void addSingleMember(Council council, String userId, ReviewCouncilLevelEnum level, String requiredRole) {
        if (!StringUtils.hasText(userId)) {
            return;
        }

        if (isAlreadyInCouncil(council, userId)) {
            throw new AppException(ErrorCode.DUPLICATE_COUNCIL_MEMBER);
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));

        validateMemberRole(user, level, requiredRole == null ? null : Set.of(requiredRole));
        addCouncilMember(council, user);
    }

    private void addSingleMember(Council council, String userId, ReviewCouncilLevelEnum level, Set<String> allowedRoles) {
        if (!StringUtils.hasText(userId)) {
            return;
        }

        if (isAlreadyInCouncil(council, userId)) {
            throw new AppException(ErrorCode.DUPLICATE_COUNCIL_MEMBER);
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));

        validateMemberRole(user, level, allowedRoles);
        addCouncilMember(council, user);
    }

    private void validateMemberRole(User user, ReviewCouncilLevelEnum level, Set<String> allowedRoles) {
        Set<String> roleNames = user.getRoles() == null
                ? Set.of()
                : user.getRoles().stream().map(Role::getName).collect(Collectors.toSet());

        if (allowedRoles == null || allowedRoles.isEmpty()) {
            return;
        }

        boolean allowed = roleNames.stream().anyMatch(allowedRoles::contains);
        if (!allowed) {
            throw new AppException(ErrorCode.ROLE_NOT_ALLOWED);
        }
    }

    private void addCouncilMember(Council council, User user) {
        CouncilMember councilMember = CouncilMember.builder()
                .council(council)
                .user(user)
                .build();

        council.getCouncilMembers().add(councilMember);
    }

    private boolean isAlreadyInCouncil(Council council, String userId) {
        if (council.getCouncilMembers() == null) {
            return false;
        }

        return council.getCouncilMembers().stream()
                .anyMatch(member -> member.getUser() != null
                        && member.getUser().getId() != null
                        && member.getUser().getId().equals(userId));
    }

    private void validateCurrentUserHasRole(String roleName) {
        User currentUser = getCurrentUser();
        boolean hasRole = currentUser.getRoles() != null && currentUser.getRoles().stream().anyMatch(role -> roleName.equals(role.getName()));
        if (!hasRole) {
            throw new AppException(ErrorCode.ROLE_NOT_ALLOWED);
        }
    }

    private void ensureInnovationRoundActive() {
        if (!innovationRoundRepository.existsActiveInnovationRound()) {
            throw new AppException(ErrorCode.INNOVATION_ROUND_NOT_ACTIVE);
        }
    }

    private User getCurrentUser() {
        String personalId = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByPersonalId(personalId)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));
    }

    private CouncilResponse toResponse(Council council) {
        List<CouncilMemberResponse> members = council.getCouncilMembers() == null
                ? new ArrayList<>()
                : council.getCouncilMembers().stream()
                .map(this::toMemberResponse)
                .toList();

        return new CouncilResponse(
                council.getId(),
                council.getName(),
                council.getFinishAt(),
                council.getReviewCouncilLevelEnum(),
                council.getDepartment() == null ? null : council.getDepartment().getId(),
                council.getDepartment() == null ? null : council.getDepartment().getDepartmentName(),
                council.getCreatedBy(),
                council.getUpdatedBy(),
                members
        );
    }

    private CouncilMemberResponse toMemberResponse(CouncilMember councilMember) {
        Set<String> roles = councilMember.getUser() == null || councilMember.getUser().getRoles() == null
                ? Set.of()
                : councilMember.getUser().getRoles().stream().map(Role::getName).collect(Collectors.toSet());

        return new CouncilMemberResponse(
                councilMember.getId(),
                councilMember.getUser() == null ? null : councilMember.getUser().getId(),
                councilMember.getUser() == null ? null : councilMember.getUser().getPersonalId(),
                councilMember.getUser() == null ? null : councilMember.getUser().getFullName(),
                roles
        );
    }

    private CouncilInnovationResponse toInnovationResponse(Innovation innovation) {
        List<ReviewScore> scores = reviewScoreRepository.findByInnovation_Id(innovation.getId());
        Integer totalScore = scores.stream()
                .map(ReviewScore::getActualScore)
                .filter(score -> score != null)
                .reduce(0, Integer::sum);
        long count = scores.stream().filter(score -> score.getActualScore() != null).count();
        double averageScore = count == 0 ? 0D : (double) totalScore / count;

        return new CouncilInnovationResponse(
                innovation.getId(),
                innovation.getInnovationName(),
                innovation.getStatus(),
                innovation.isScore(),
                averageScore,
                count
        );
    }
}