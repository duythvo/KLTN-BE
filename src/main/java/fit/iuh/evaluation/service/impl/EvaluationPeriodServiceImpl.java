package fit.iuh.evaluation.service.impl;

import fit.iuh.evaluation.audit.AuditLog;
import fit.iuh.evaluation.audit.AuditLogRepository;
import fit.iuh.shared.util.JsonUtils;
import fit.iuh.evaluation.dto.CreatePeriodRequest;
import fit.iuh.evaluation.dto.PeriodResponseDto;
import fit.iuh.evaluation.engine.dto.RuleSetConfigSnapshot;
import fit.iuh.evaluation.entity.EvaluationPeriod;
import fit.iuh.evaluation.entity.RuleSet;
import fit.iuh.evaluation.entity.enums.PeriodStatus;
import fit.iuh.evaluation.repository.EvaluationPeriodRepository;
import fit.iuh.evaluation.repository.RuleSetRepository;
import fit.iuh.evaluation.service.EvaluationPeriodService;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.List;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Slf4j
public class EvaluationPeriodServiceImpl implements EvaluationPeriodService {

    EvaluationPeriodRepository periodRepository;
    RuleSetRepository ruleSetRepository;
    AuditLogRepository auditLogRepository;
    ObjectMapper objectMapper = new ObjectMapper();

    @Override
    @Transactional(readOnly = true)
    public EvaluationPeriod getActivePeriod() {
        return periodRepository.findFirstByStatusOrderByStartDateDesc(PeriodStatus.OPEN)
                .orElseThrow(() -> new AppException(ErrorCode.PERIOD_NOT_FOUND, "Không có đợt đánh giá nào đang mở"));
    }

    @Override
    @Transactional(readOnly = true)
    public EvaluationPeriod getPeriodById(String id) {
        return periodRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.PERIOD_NOT_FOUND));
    }

    @Override
    @Transactional(readOnly = true)
    public List<PeriodResponseDto> getAllPeriods() {
        return periodRepository.findAll().stream()
                .map(this::toResponseDto)
                .toList();
    }

    @Override
    @Transactional
    public PeriodResponseDto createPeriod(CreatePeriodRequest request, String actorId) {
        if (periodRepository.existsByAcademicYear(request.getAcademicYear())) {
            throw new AppException(ErrorCode.PERIOD_ACADEMIC_YEAR_EXISTED, "Năm học này đã có đợt đánh giá tồn tại trên hệ thống, vui lòng kiểm tra lại");
        }

        if (request.getEndDate().before(request.getStartDate())) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Ngày kết thúc phải sau ngày bắt đầu");
        }

        EvaluationPeriod period = EvaluationPeriod.builder()
                .academicYear(request.getAcademicYear())
                .name(request.getName())
                .startDate(request.getStartDate())
                .personalDeadline(request.getPersonalDeadline())
                .unitDeadline(request.getUnitDeadline())
                .endDate(request.getEndDate())
                .status(PeriodStatus.OPEN)
                .build();

        EvaluationPeriod saved = periodRepository.save(period);

        // Khởi tạo RuleSet CV882 mặc định cho đợt đánh giá này
        try {
            RuleSetConfigSnapshot defaultRules = RuleSetConfigSnapshot.defaultCv882();
            String paramsJson = objectMapper.writeValueAsString(defaultRules);
            RuleSet ruleSet = RuleSet.builder()
                    .period(saved)
                    .ruleVersion("CV882-V1")
                    .parametersJson(paramsJson)
                    .description("Quy tắc xét thi đua chuẩn CV 882 khởi tạo tự động")
                    .isActive(true)
                    .createdBy(actorId)
                    .build();
            ruleSetRepository.save(ruleSet);
        } catch (Exception e) {
            log.warn("Không thể serialize RuleSet mặc định: {}", e.getMessage());
        }

        // Ghi AuditLog
        try {
            auditLogRepository.save(AuditLog.builder()
                    .actorId(actorId != null ? actorId : "SYSTEM")
                    .actorRole("ADMIN_TCHC")
                    .actionType("CREATE_EVALUATION_PERIOD")
                    .targetEntityType("EvaluationPeriod")
                    .targetEntityId(saved.getId())
                    .status("SUCCESS")
                    .detailsJson(JsonUtils.mapToJson("academicYear", saved.getAcademicYear()))
                    .build());
        } catch (Exception logEx) {
            log.warn("Không thể ghi audit log: {}", logEx.getMessage());
        }

        return toResponseDto(saved);
    }

    @Override
    @Transactional
    public PeriodResponseDto updatePeriodStatus(String periodId, PeriodStatus status, String actorId) {
        EvaluationPeriod period = getPeriodById(periodId);
        period.setStatus(status);
        EvaluationPeriod updated = periodRepository.save(period);

        try {
            auditLogRepository.save(AuditLog.builder()
                    .actorId(actorId != null ? actorId : "SYSTEM")
                    .actorRole("ADMIN_TCHC")
                    .actionType("UPDATE_PERIOD_STATUS")
                    .targetEntityType("EvaluationPeriod")
                    .targetEntityId(updated.getId())
                    .status("SUCCESS")
                    .detailsJson(JsonUtils.mapToJson("status", status != null ? status.name() : null))
                    .build());
        } catch (Exception logEx) {
            log.warn("Không thể ghi audit log: {}", logEx.getMessage());
        }

        return toResponseDto(updated);
    }

    private PeriodResponseDto toResponseDto(EvaluationPeriod p) {
        return PeriodResponseDto.builder()
                .id(p.getId())
                .academicYear(p.getAcademicYear())
                .name(p.getName())
                .startDate(p.getStartDate())
                .personalDeadline(p.getPersonalDeadline())
                .unitDeadline(p.getUnitDeadline())
                .endDate(p.getEndDate())
                .status(p.getStatus())
                .createdAt(p.getCreatedAt())
                .build();
    }
}
