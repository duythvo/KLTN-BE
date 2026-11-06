package fit.iuh.evaluation.service.impl;

import fit.iuh.evaluation.dto.PersonalCvDto;
import fit.iuh.evaluation.entity.PersonalCv;
import fit.iuh.evaluation.entity.PersonalEvaluation;
import fit.iuh.evaluation.entity.enums.CvFormType;
import fit.iuh.evaluation.repository.PersonalCvRepository;
import fit.iuh.evaluation.repository.PersonalEvaluationRepository;
import fit.iuh.evaluation.service.PersonalCvService;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.repository.user.UserRepository;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class PersonalCvServiceImpl implements PersonalCvService {

    PersonalCvRepository personalCvRepository;
    PersonalEvaluationRepository personalEvaluationRepository;
    UserRepository userRepository;

    @Override
    @Transactional(readOnly = true)
    public PersonalCvDto getPersonalCv(String userId, String academicYear) {
        return personalCvRepository.findByUserIdAndAcademicYear(userId, academicYear)
                .map(this::toDto)
                .orElse(null);
    }

    @Override
    @Transactional
    public PersonalCvDto savePersonalCv(PersonalCvDto dto, String actorUserId) {
        User user = userRepository.findById(actorUserId)
                .or(() -> userRepository.findByPersonalId(actorUserId))
                .orElse(null);

        String targetUserId = user != null ? user.getId() : actorUserId;
        String academicYear = dto.getAcademicYear() != null ? dto.getAcademicYear() : "2026-2027";

        PersonalCv cv = personalCvRepository.findByUserIdAndAcademicYear(targetUserId, academicYear)
                .orElseGet(() -> {
                    PersonalEvaluation eval = personalEvaluationRepository.findByPeriodIdAndUserId(dto.getEvaluationId(), targetUserId)
                            .or(() -> personalEvaluationRepository.findAll().stream()
                                    .filter(e -> targetUserId.equals(e.getUserId()))
                                    .findFirst())
                            .orElse(null);

                    return PersonalCv.builder()
                            .userId(targetUserId)
                            .academicYear(academicYear)
                            .evaluation(eval)
                            .cvType(dto.getCvType() != null ? dto.getCvType() : CvFormType.MAU_09_VIEN_CHUC)
                            .build();
                });

        cv.setCvType(dto.getCvType() != null ? dto.getCvType() : CvFormType.MAU_09_VIEN_CHUC);
        cv.setCurrentPosition(dto.getCurrentPosition());
        cv.setCurrentAcademicRank(dto.getCurrentAcademicRank());
        cv.setCurrentDegree(dto.getCurrentDegree());
        cv.setSalaryGrade(dto.getSalaryGrade());
        cv.setFamilyCircumstance(dto.getFamilyCircumstance());
        cv.setHealthStatus(dto.getHealthStatus());
        cv.setAssetsAndIncome(dto.getAssetsAndIncome());
        cv.setForeignRelations(dto.getForeignRelations());

        PersonalCv saved = personalCvRepository.save(cv);
        return toDto(saved);
    }

    private PersonalCvDto toDto(PersonalCv cv) {
        return PersonalCvDto.builder()
                .id(cv.getId())
                .evaluationId(cv.getEvaluation() != null ? cv.getEvaluation().getId() : null)
                .userId(cv.getUserId())
                .academicYear(cv.getAcademicYear())
                .cvType(cv.getCvType())
                .currentPosition(cv.getCurrentPosition())
                .currentAcademicRank(cv.getCurrentAcademicRank())
                .currentDegree(cv.getCurrentDegree())
                .salaryGrade(cv.getSalaryGrade())
                .familyCircumstance(cv.getFamilyCircumstance())
                .healthStatus(cv.getHealthStatus())
                .assetsAndIncome(cv.getAssetsAndIncome())
                .foreignRelations(cv.getForeignRelations())
                .updatedAt(cv.getUpdatedAt())
                .build();
    }
}
