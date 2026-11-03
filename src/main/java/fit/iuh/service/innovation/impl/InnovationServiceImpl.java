package fit.iuh.service.innovation.impl;

import fit.iuh.dto.request.innovation.InnovationAttachmentRequest;
import fit.iuh.dto.request.innovation.InnovationCoInnovationRequest;
import fit.iuh.dto.request.innovation.InnovationCreateRequest;
import fit.iuh.dto.response.PageResponse;
import fit.iuh.dto.response.InnovationResponse;
import fit.iuh.dto.response.InnovationRoundResponse;
import fit.iuh.dto.response.innovation.InnovationStatisticsResponse;
import fit.iuh.entity.*;
import fit.iuh.entity.enums.FileTypeEnum;
import fit.iuh.entity.enums.InnovationStatus;
import fit.iuh.exception.AppException;
import fit.iuh.exception.ErrorCode;
import fit.iuh.mapper.InnovationMapper;
import fit.iuh.repository.AttachmentRepository;
import fit.iuh.repository.CoInnovationRepository;
import fit.iuh.repository.department.DepartmentRepository;
import fit.iuh.repository.innovation.InnovationRepository;
import fit.iuh.constant.PredefinedRole;
import fit.iuh.repository.council.CouncilInnovationRepository;
import fit.iuh.repository.innovation.InnovationRoundRepository;
import fit.iuh.repository.user.UserRepository;
import fit.iuh.service.innovation.InnovationService;
import fit.iuh.service.innovation.InnovationSchedule;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.CachePut;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Slf4j
public class InnovationServiceImpl implements InnovationService {
    InnovationRepository innovationRepository;
    AttachmentRepository attachmentRepository;
    CoInnovationRepository coInnovationRepository;
    InnovationRoundRepository innovationRoundRepository;
    DepartmentRepository departmentRepository;
    UserRepository userRepository;
    InnovationMapper innovationMapper;
    CouncilInnovationRepository councilInnovationRepository;

    @Override
    @Transactional
    @CacheEvict(value = "innovations", allEntries = true)
    public InnovationResponse createInnovation(InnovationCreateRequest request) {
        User currentUser = getCurrentUser();

        if (!isValidAction(request.action())) {
            throw new AppException(ErrorCode.INVALID_KEY);
        }


        Innovation innovation = Innovation.builder()
                .innovationName(request.innovationName())
                .basicText(request.basicText())
                .status(request.action() != null && request.action().equalsIgnoreCase("SUBMIT")
                        ? InnovationStatus.SUBMITTED : InnovationStatus.DRAFT)
                .isScore(Boolean.TRUE.equals(request.isScore()))
                .createdBy(currentUser.getPersonalId())
                .updateBy(currentUser.getPersonalId())
                .user(currentUser)
                .build();

        if (request.innovationRoundId() != null && !request.innovationRoundId().isBlank()) {
            innovation.setInnovationRound(innovationRoundRepository.findById(request.innovationRoundId())
                    .orElseThrow(() -> new AppException(ErrorCode.INNOVATION_ROUND_NOT_FOUND)));
        }
        if (innovation.getStatus() == InnovationStatus.SUBMITTED) {
            InnovationRound round = innovation.getInnovationRound() != null ? innovation.getInnovationRound() : getActiveRound();
            InnovationSchedule.requireSubmission(round, today());
            innovation.setInnovationRound(round);
        }
        innovation = innovationRepository.save(innovation);

        //saveFormData(innovation, request.formData());
        saveAttachments(innovation, request.attachments());
        saveCoInnovations(innovation, request.coInnovations());

        return innovationMapper.toInnovationResponse(innovation);
    }

    @Override
    @Transactional
    @Caching(
            evict = { @CacheEvict(value = "innovations", allEntries = true) },
            put = { @CachePut(value = "innovation", key = "#innovationId") }
    )
    public InnovationResponse submitInnovation(String innovationId) {
        Innovation innovation = innovationRepository.findById(innovationId)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));
        User currentUser = getCurrentUser();

        if (!Objects.equals(innovation.getCreatedBy(), currentUser.getPersonalId())) {
            throw new AppException(ErrorCode.UNAUTHORIZED);
        }

        if (innovation.getStatus() != InnovationStatus.DRAFT) {
            throw new AppException(ErrorCode.INVALID_KEY);
        }

        InnovationRound activeRound = innovation.getInnovationRound() != null ? innovation.getInnovationRound() : getActiveRound();
        InnovationSchedule.requireSubmission(activeRound, today());
        innovation.setInnovationRound(activeRound);

        innovation.setStatus(InnovationStatus.SUBMITTED);
        return innovationMapper.toInnovationResponse(innovation);
    }

    @Override
    @Cacheable(value = "innovations", key = "'my:' + T(org.springframework.security.core.context.SecurityContextHolder).getContext().getAuthentication().getName() + ':' + #status + ':' + #keyword + ':' + #pageable.pageNumber + ':' + #pageable.pageSize")
    public PageResponse<InnovationResponse> getMyInnovations(Pageable pageable, String status, String keyword) {
        User currentUser = getCurrentUser();
        Page<Innovation> page = innovationRepository.searchMyInnovations(currentUser.getId(), status, keyword, pageable);
        return PageResponse.from(page.map(innovationMapper::toInnovationResponse));
    }

    @Override
    public PageResponse<InnovationResponse> getDepartmentInnovations(Pageable pageable, String roundId, String status, String keyword) {
        User currentUser = getCurrentUser();
        String departmentId = currentUser.getDepartment() != null ? currentUser.getDepartment().getId() : null;
        if (departmentId == null) {
            return PageResponse.from(Page.empty(pageable));
        }
        Page<Innovation> page = innovationRepository.searchDepartmentInnovations(departmentId, roundId, status, keyword, pageable);
        return PageResponse.from(page.map(innovationMapper::toInnovationResponse));
    }

    @Override
    public PageResponse<InnovationResponse> getAllInnovations(Pageable pageable, String departmentId, String roundId, String status, String keyword) {
        Page<Innovation> page = innovationRepository.searchAllInnovations(departmentId, roundId, status, keyword, pageable);
        return PageResponse.from(page.map(innovationMapper::toInnovationResponse));
    }

    @Override
    @Cacheable(value = "innovation", key = "#innovationId")
    public InnovationResponse getInnovationById(String innovationId) {
        Innovation innovation = innovationRepository.findById(innovationId)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));
        return innovationMapper.toInnovationResponse(innovation);
    }

    @Override
    @Transactional
    @Caching(
            evict = { @CacheEvict(value = "innovations", allEntries = true) },
            put = { @CachePut(value = "innovation", key = "#innovationId") }
    )
    public InnovationResponse updateInnovation(String innovationId, InnovationCreateRequest request) {
        Innovation innovation = innovationRepository.findById(innovationId)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));
        User currentUser = getCurrentUser();
        if (!Objects.equals(innovation.getCreatedBy(), currentUser.getPersonalId())) {
            throw new AppException(ErrorCode.UNAUTHORIZED);
        }
        if (innovation.getStatus() != InnovationStatus.DRAFT) {
            throw new AppException(ErrorCode.INVALID_KEY);
        }
        if (!isValidAction(request.action())) throw new AppException(ErrorCode.INVALID_KEY);
        if (request.innovationRoundId() != null && !request.innovationRoundId().isBlank()) {
            if (innovation.getInnovationRound() != null && !request.innovationRoundId().equals(innovation.getInnovationRound().getId())) {
                throw new AppException(ErrorCode.INVALID_KEY);
            }
            if (innovation.getInnovationRound() == null) {
                innovation.setInnovationRound(innovationRoundRepository.findById(request.innovationRoundId())
                        .orElseThrow(() -> new AppException(ErrorCode.INNOVATION_ROUND_NOT_FOUND)));
            }
        }
        if ("SUBMIT".equalsIgnoreCase(request.action())) {
            InnovationRound round = innovation.getInnovationRound() != null ? innovation.getInnovationRound() : getActiveRound();
            InnovationSchedule.requireSubmission(round, today());
            innovation.setInnovationRound(round);
        }
        innovation.setInnovationName(request.innovationName());
        innovation.setBasicText(request.basicText());
        innovation.setScore(Boolean.TRUE.equals(request.isScore()));
        innovation.setStatus(request.action() != null && request.action().equalsIgnoreCase("SUBMIT")
                ? InnovationStatus.SUBMITTED : InnovationStatus.DRAFT);
        innovation.setUpdateBy(currentUser.getPersonalId());
        innovation = innovationRepository.save(innovation);
        return innovationMapper.toInnovationResponse(innovation);
    }

    @Override
    @Cacheable(value = "innovation", key = "'statistics'")
    public InnovationStatisticsResponse getStatistics() {
        List<Object[]> statusCounts = innovationRepository.countByStatusGroup();

        long totalInnovations = 0;
        long approved = 0;
        long pending = 0;
        long rejected = 0;
        Map<String, Long> statusMap = new LinkedHashMap<>();

        for (Object[] row : statusCounts) {
            String status = (String) row[0];
            Long count = ((Number) row[1]).longValue();
            totalInnovations += count;
            statusMap.put(status, count);

            switch (status) {
                case "KHOA_APPROVED", "TRUONG_APPROVED", "FINAL_APPROVED" -> approved += count;
                case "KHOA_REJECTED", "TRUONG_REJECTED" -> rejected += count;
                default -> pending += count;
            }
        }

        long finalTotal = totalInnovations;
        long finalApproved = approved;
        long finalPending = pending;
        long finalRejected = rejected;

        List<InnovationStatisticsResponse.StatusRatio> byStatus = statusMap.entrySet().stream()
                .map(entry -> InnovationStatisticsResponse.StatusRatio.builder()
                        .status(entry.getKey())
                        .count(entry.getValue())
                        .percentage(finalTotal > 0 ? Math.round(entry.getValue() * 10000.0 / finalTotal) / 100.0 : 0)
                        .build())
                .toList();

        List<InnovationStatisticsResponse.MonthlyCount> newPerMonth = innovationRepository.countNewPerMonth().stream()
                .map(row -> InnovationStatisticsResponse.MonthlyCount.builder()
                        .month((String) row[0])
                        .count(((Number) row[1]).longValue())
                        .build())
                .toList();

        return InnovationStatisticsResponse.builder()
                .totalInnovations(finalTotal)
                .approved(finalApproved)
                .pending(finalPending)
                .rejected(finalRejected)
                .newPerMonth(newPerMonth)
                .byStatus(byStatus)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public InnovationRoundResponse checkInnovationRound() {
        InnovationRound innovationRound = getActiveRound();
        return innovationMapper.toInnovationRoundResponse(innovationRound);
    }

    @Override
    @Transactional
    @CacheEvict(value = {"innovations", "innovation"}, allEntries = true)
    public void deleteInnovation(String innovationId) {
        Innovation innovation = innovationRepository.findById(innovationId)
                .orElseThrow(() -> new AppException(ErrorCode.INNOVATION_NOT_FOUND));

        User currentUser = getCurrentUser();
        boolean isAdmin = currentUser.getRoles() != null && currentUser.getRoles().stream()
                .anyMatch(r -> PredefinedRole.ADMIN_ROLE.equals(r.getName())
                        || PredefinedRole.QUAN_TRI_VIEN_HE_THONG.equals(r.getName())
                        || PredefinedRole.QUAN_TRI_VIEN_QLKH_HTQT.equals(r.getName()));

        boolean isAuthor = innovation.getUser() != null
                && Objects.equals(innovation.getUser().getId(), currentUser.getId());

        if (!isAdmin && !isAuthor) {
            throw new AppException(ErrorCode.UNAUTHORIZED);
        }

        // Tác giả chỉ được phép xóa khi sáng kiến ở trạng thái DRAFT
        if (!isAdmin && innovation.getStatus() != null && innovation.getStatus() != InnovationStatus.DRAFT) {
            throw new AppException(ErrorCode.ROLE_NOT_ALLOWED);
        }

        // Gỡ liên kết hội đồng nếu có
        councilInnovationRepository.deleteByInnovation_Id(innovationId);

        innovationRepository.delete(innovation);
        log.info("Innovation deleted successfully: {}", innovationId);
    }

    private User getCurrentUser() {
        String personalId = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByPersonalId(personalId)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));
    }

    private java.time.LocalDate today() {
        return InnovationSchedule.today();
    }

    private InnovationRound getActiveRound() {
        return innovationRoundRepository.findAll().stream()
                .filter(round -> InnovationSchedule.isOpen(round, today()))
                .sorted(Comparator.comparing(InnovationRound::getStartDate).reversed()
                        .thenComparing(InnovationRound::getId, Comparator.nullsLast(Comparator.naturalOrder())))
                .findFirst()
                .orElseThrow(() -> new AppException(ErrorCode.SUBMISSION_WINDOW_CLOSED));
    }

    private boolean isValidAction(String action) {
        return action == null || action.equalsIgnoreCase("DRAFT") || action.equalsIgnoreCase("SUBMIT");
    }

    private void saveAttachments(Innovation innovation, List<InnovationAttachmentRequest> attachments) {
        if (attachments == null) return;
        for (InnovationAttachmentRequest item : attachments) {
            Attachment attachment = Attachment.builder()
                    .innovation(innovation)
                    .fileName(item.fileName())
                    .pathUrl(item.pathUrl())
                    .type(parseFileType(item.type()))
                    .fileSize(item.fileSize())
                    .build();
            attachmentRepository.save(attachment);
        }
    }

    private void saveCoInnovations(Innovation innovation, List<InnovationCoInnovationRequest> coInnovations) {
        if (coInnovations == null) return;
        for (InnovationCoInnovationRequest item : coInnovations) {
            CoInnovation coInnovation = CoInnovation.builder()
                    .innovation(innovation)
                    .coInnovatorFullName(item.coInnovatorFullName())
                    .coInnovatorDepartmentName(item.coInnovatorDepartmentName())
                    .contactInfo(item.contactInfo())
                    .build();
            coInnovationRepository.save(coInnovation);
        }
    }

    private FileTypeEnum parseFileType(String type) {
        if (type == null) return null;
        try {
            return FileTypeEnum.valueOf(type.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
