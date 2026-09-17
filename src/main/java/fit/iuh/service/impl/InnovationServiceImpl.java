package fit.iuh.service.impl;

import fit.iuh.dto.request.InnovationAttachmentRequest;
import fit.iuh.dto.request.InnovationCoInnovationRequest;
import fit.iuh.dto.request.InnovationCreateRequest;
import fit.iuh.dto.request.InnovationFormDataRequest;
import fit.iuh.dto.response.innovation.InnovationListResponse;
import fit.iuh.dto.response.innovation.InnovationResponse;
import fit.iuh.entity.*;
import fit.iuh.entity.enums.ActionType;
import fit.iuh.entity.enums.InnovationStatus;
import fit.iuh.entity.enums.PhaseTypeEnum;
import fit.iuh.exception.AppException;
import fit.iuh.exception.ErrorCode;
import fit.iuh.mapper.AttachmentMapper;
import fit.iuh.mapper.CoInnovationMapper;
import fit.iuh.mapper.FormDataMapper;
import fit.iuh.mapper.InnovationMapper;
import fit.iuh.repository.*;
import fit.iuh.repository.user.UserRepository;
import fit.iuh.service.InnovationService;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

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
    private final InnovationPhaseRepository innovationPhaseRepository;
    private final FormDataMapper formDataMapper;
    private final AttachmentMapper attachmentMapper;
    private final CoInnovationMapper coInnovationMapper;


    @Override
    public InnovationResponse createInnovation(InnovationCreateRequest request) {
        if(!checkInnovationRoundBeAbleToCreate()){
            throw new IllegalArgumentException("Can not create");
        }

        User currentUser = getCurrentUser();

        Innovation innovation = innovationMapper.toInnovation(request);

        innovation.setStatus(
                request.action() == ActionType.SUBMIT
                        ? InnovationStatus.SUBMITTED
                        : InnovationStatus.DRAFT
        );

        innovationRepository.save(innovation);

        saveFormData(innovation, request.formData());

        saveAttachments(innovation, request.attachments());

        saveCoInnovations(innovation, request.coInnovations());

        return innovationMapper.toInnovationResponse(innovation);
    }

    @Override
    public InnovationResponse getInnovationById(String innovationId) {
        return innovationMapper.toInnovationResponse(innovationRepository.getInnovationById(innovationId));
    }

    @Override
    public InnovationResponse updateInnovation(String innovationId, InnovationCreateRequest request) {
        return null;
    }

    @Override
    public Map<String, Long> getStatistics() {
        return Map.of();
    }

    @Override
    public Page<InnovationListResponse> getAllByUser(int page, int size) {
        var context = SecurityContextHolder.getContext();
        String personalId = context.getAuthentication().getName();

        User currentUser = userRepository.findByPersonalId(personalId).orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));
        Pageable pageable = PageRequest.of(page,size, Sort.by("startDate").descending());
        return innovationRepository.findByUser(currentUser, pageable).map(innovationMapper::toInnovationListResponse);
    }



    private boolean checkInnovationRoundBeAbleToCreate(){
        InnovationRound innovationRound = innovationRoundRepository.getInnovationRoundIsActive();
        if(innovationRound == null){
            throw new IllegalArgumentException("Innovation Round is null");
        }

        if(checkInnovationPhaseInSubmmitPhase(innovationRound.getId())){
            return true;
        }
        return false;
    }

    private User getCurrentUser(){
        var context = SecurityContextHolder.getContext();
        String personalId = context.getAuthentication().getName();

        return userRepository.findByPersonalId(personalId).orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));
    }

    private boolean checkInnovationPhaseInSubmmitPhase(String innovationRoundId){
        InnovationPhase innovationPhase = innovationPhaseRepository.getInnovationPhaseCurrent(innovationRoundId);
        if(innovationPhase == null){
            throw new IllegalArgumentException("InnovationPhase is null");
        }

        if(innovationPhase.getPhaseType() == PhaseTypeEnum.SUBMISSION){
            return true;
        }
        return false;
    }

    private void saveFormData(
            Innovation innovation,
            List<InnovationFormDataRequest> requests) {

        if (requests == null || requests.isEmpty()) {
            return;
        }

        List<FormData> formDataList = new ArrayList<>();

        for (InnovationFormDataRequest request : requests) {

            FormField formField = formFieldRepository
                    .findById(request.formFieldId())
                    .orElseThrow(() -> new IllegalArgumentException("Field not found"));

            FormData formData = formDataMapper.toFormData(request);

            formData.setInnovation(innovation);
            formData.setFormField(formField);

            formDataList.add(formData);
        }

        formDataRepository.saveAll(formDataList);
    }

    private void saveAttachments(
            Innovation innovation,
            List<InnovationAttachmentRequest> requests) {

        if (requests == null || requests.isEmpty()) {
            return;
        }

        List<Attachment> attachments =
                attachmentMapper.toAttachments(requests);

        attachments.forEach(item ->
                item.setInnovation(innovation));

        attachmentRepository.saveAll(attachments);
    }

    private void saveCoInnovations(
            Innovation innovation,
            List<InnovationCoInnovationRequest> requests) {

        if (requests == null || requests.isEmpty()) {
            return;
        }

        List<CoInnovation> coInnovations =
                coInnovationMapper.toConInnovations(requests);

        coInnovations.forEach(item ->
                item.setInnovation(innovation));

        coInnovationRepository.saveAll(coInnovations);
    }

}
