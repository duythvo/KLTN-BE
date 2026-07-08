package fit.iuh.service.impl;

import fit.iuh.dto.request.InnovationAttachmentRequest;
import fit.iuh.dto.request.InnovationCoInnovationRequest;
import fit.iuh.dto.request.InnovationCreateRequest;
import fit.iuh.dto.request.InnovationFormDataRequest;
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
import fit.iuh.repository.DepartmentRepository;
import fit.iuh.repository.FormDataRepository;
import fit.iuh.repository.FormFieldRepository;
import fit.iuh.repository.InnovationRepository;
import fit.iuh.repository.InnovationRoundRepository;
import fit.iuh.repository.user.UserRepository;
import fit.iuh.service.InnovationService;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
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

        saveFormData(innovation, request.formData());
        saveAttachments(innovation, request.attachments());
        saveCoInnovations(innovation, request.coInnovations());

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
        return innovationMapper.toInnovationResponse(innovation);
    }

    @Override
    public Page<InnovationResponse> getMyInnovations(Pageable pageable, String status, String keyword) {
        User currentUser = getCurrentUser();
        Page<Innovation> page = innovationRepository.findByUser(currentUser, pageable);
        return page.map(innovationMapper::toInnovationResponse);
    }

    @Override
    public InnovationResponse getInnovationById(String innovationId) {
        Innovation innovation = innovationRepository.findById(innovationId)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));
        return innovationMapper.toInnovationResponse(innovation);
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
        return innovationMapper.toInnovationResponse(innovation);
    }

    @Override
    public Map<String, Long> getStatistics() {
        return Map.of("draft", 0L, "submitted", 0L);
    }

    @Override
    public InnovationRoundResponse checkInnovationRound() {
        InnovationRound innovationRound = getActiveRound();

        return innovationMapper.toInnovationRoundResponse(innovationRound);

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

    private void saveFormData(Innovation innovation, List<InnovationFormDataRequest> formDataRequests) {
        if (formDataRequests == null) return;
        for (InnovationFormDataRequest item : formDataRequests) {
            FormField formField = formFieldRepository.findAll().stream()
                    .filter(field -> Objects.equals(field.getFieldKey(), item.fieldKey()))
                    .findFirst()
                    .orElse(null);
            if (formField == null) continue;
            FormData formData = FormData.builder()
                    .innovation(innovation)
                    .formField(formField)
                    .value(item.value())
                    .build();
            formDataRepository.save(formData);
        }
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
