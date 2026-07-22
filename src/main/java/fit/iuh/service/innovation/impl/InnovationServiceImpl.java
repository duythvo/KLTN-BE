package fit.iuh.service.innovation.impl;

import fit.iuh.dto.request.innovation.InnovationAttachmentRequest;
import fit.iuh.dto.request.innovation.InnovationCoInnovationRequest;
import fit.iuh.dto.request.innovation.InnovationCreateRequest;
import fit.iuh.dto.request.innovation.InnovationFormDataRequest;
import fit.iuh.dto.response.PageResponse;
import fit.iuh.dto.response.InnovationResponse;
import fit.iuh.dto.response.InnovationRoundResponse;
import fit.iuh.entity.*;
import fit.iuh.entity.enums.FileTypeEnum;
import fit.iuh.entity.enums.InnovationStatus;
import fit.iuh.exception.AppException;
import fit.iuh.exception.ErrorCode;
import fit.iuh.mapper.InnovationMapper;
import fit.iuh.repository.AttachmentRepository;
import fit.iuh.repository.CoInnovationRepository;
import fit.iuh.repository.department.DepartmentRepository;
import fit.iuh.repository.form.FormDataRepository;
import fit.iuh.repository.form.FormFieldRepository;
import fit.iuh.repository.innovation.InnovationRepository;
import fit.iuh.repository.innovation.InnovationRoundRepository;
import fit.iuh.repository.user.UserRepository;
import fit.iuh.service.cache.RedisJsonCacheService;
import fit.iuh.service.innovation.InnovationService;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.*;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Slf4j
public class InnovationServiceImpl implements InnovationService {
    InnovationRepository innovationRepository;
    FormDataRepository formDataRepository;
    AttachmentRepository attachmentRepository;
    CoInnovationRepository coInnovationRepository;
    InnovationRoundRepository innovationRoundRepository;
    DepartmentRepository departmentRepository;
    UserRepository userRepository;
    FormFieldRepository formFieldRepository;
    InnovationMapper innovationMapper;
    RedisJsonCacheService cacheService;

    @Override
    @Transactional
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

        innovation = innovationRepository.save(innovation);

        //saveFormData(innovation, request.formData());
        saveAttachments(innovation, request.attachments());
        saveCoInnovations(innovation, request.coInnovations());
        cacheService.evictByPrefix("innovations:list:");
        cacheService.evictByPrefix("innovation-round:active:");

        return innovationMapper.toInnovationResponse(innovation);
    }

    @Override
    @Transactional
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

        InnovationRound activeRound = getActiveRound();
        if (activeRound == null) {
            throw new AppException(ErrorCode.INVALID_KEY);
        }

        innovation.setStatus(InnovationStatus.SUBMITTED);
        cacheService.evictByPrefix("innovations:list:");
        return innovationMapper.toInnovationResponse(innovation);
    }

    @Override
    public PageResponse<InnovationResponse> getMyInnovations(Pageable pageable, String status, String keyword) {
        User currentUser = getCurrentUser();
        String cacheKey = "innovations:list:" + currentUser.getId() + ":" + String.valueOf(status) + ":" + String.valueOf(keyword) + ":" + pageable.getPageNumber() + ":" + pageable.getPageSize();
        return cacheService.getPage(cacheKey, InnovationResponse.class)
                .orElseGet(() -> {
                    Page<Innovation> page = innovationRepository.searchMyInnovations(currentUser.getId(), status, keyword, pageable);
                    PageResponse<InnovationResponse> response = PageResponse.from(page.map(innovationMapper::toInnovationResponse));
                    cacheService.putPage(cacheKey, response, Duration.ofMinutes(5), InnovationResponse.class);
                    return response;
                });
    }

    @Override
    public InnovationResponse getInnovationById(String innovationId) {
        String cacheKey = "innovation:detail:" + innovationId;
        return cacheService.get(cacheKey, InnovationResponse.class)
            .orElseGet(() -> {
                Innovation innovation = innovationRepository.findById(innovationId)
                    .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));
                InnovationResponse response = innovationMapper.toInnovationResponse(innovation);
                cacheService.put(cacheKey, response, Duration.ofMinutes(10));
                return response;
            });
    }

    @Override
    @Transactional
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
        innovation.setInnovationName(request.innovationName());
        innovation.setBasicText(request.basicText());
        innovation.setScore(Boolean.TRUE.equals(request.isScore()));
        innovation.setStatus(request.action() != null && request.action().equalsIgnoreCase("SUBMIT")
                ? InnovationStatus.SUBMITTED : InnovationStatus.DRAFT);
        innovation.setUpdateBy(currentUser.getPersonalId());
        innovation = innovationRepository.save(innovation);
        cacheService.evictByPrefix("innovations:list:");
        cacheService.evictByPrefix("innovation:detail:");
        return innovationMapper.toInnovationResponse(innovation);
    }

    @Override
    public Map<String, Long> getStatistics() {
        return Map.of("draft", 0L, "submitted", 0L);
    }

    @Override
    public InnovationRoundResponse checkInnovationRound() {
        String cacheKey = "innovation-round:active";
        return cacheService.get(cacheKey, InnovationRoundResponse.class)
                .orElseGet(() -> {
                    InnovationRound innovationRound = getActiveRound();
                    InnovationRoundResponse response = innovationMapper.toInnovationRoundResponse(innovationRound);
                    cacheService.put(cacheKey, response, Duration.ofMinutes(5));
                    return response;
                });

    }

    private User getCurrentUser() {
        String personalId = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByPersonalId(personalId)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));
    }

    private InnovationRound getActiveRound() {
        return innovationRoundRepository.findAll().stream()
            .filter(round -> round.getStartDate() != null && round.getEndDate() != null)
            .filter(round -> round.getStartDate().before(new Date()) && round.getEndDate().after(new Date()))
            .findFirst()
            .orElseThrow(() -> new AppException(ErrorCode.INVALID_KEY));
    }

    private boolean isValidAction(String action) {
        return action == null || action.equalsIgnoreCase("DRAFT") || action.equalsIgnoreCase("SUBMIT");
    }

//    private void saveFormData(Innovation innovation, List<InnovationFormDataRequest> formDataRequests) {
//        if (formDataRequests == null) return;
//        for (InnovationFormDataRequest item : formDataRequests) {
//            FormField formField = formFieldRepository.findAll().stream()
//                    .filter(field -> Objects.equals(field.getFieldKey(), item.fieldKey()))
//                    .findFirst()
//                    .orElse(null);
//            if (formField == null) continue;
//            FormData formData = FormData.builder()
//                    .innovation(innovation)
//                    .formField(formField)
//                    .value(item.value())
//                    .build();
//            formDataRepository.save(formData);
//        }
//    }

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

//    private InnovationResponse toResponse(Innovation innovation) {
//        return InnovationResponse.builder()
//                .id(innovation.getId())
//                .innovationName(innovation.getInnovationName())
//                .basicText(innovation.getBasicText())
//                .status(innovation.getStatus())
//                .isScore(innovation.isScore())
//                .createdAt(innovation.getCreatedAt())
//                .updatedAt(innovation.getUpdatedAt())
//                .createdBy(innovation.getCreatedBy())
//                .updateBy(innovation.getUpdateBy())
//                .build();
//    }
}
