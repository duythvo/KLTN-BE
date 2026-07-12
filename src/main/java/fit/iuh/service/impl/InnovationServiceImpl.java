package fit.iuh.service.impl;

import fit.iuh.dto.response.innovation.InnovationListResponse;
import fit.iuh.entity.*;
import fit.iuh.entity.enums.PhaseTypeEnum;
import fit.iuh.exception.AppException;
import fit.iuh.exception.ErrorCode;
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

}
