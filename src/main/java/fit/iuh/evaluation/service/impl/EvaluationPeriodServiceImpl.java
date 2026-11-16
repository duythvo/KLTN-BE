package fit.iuh.evaluation.service.impl;

import fit.iuh.evaluation.audit.AuditLog;
import fit.iuh.evaluation.audit.AuditLogRepository;
import fit.iuh.shared.util.JsonUtils;
import fit.iuh.evaluation.dto.CreatePeriodRequest;
import fit.iuh.evaluation.dto.EndStageEarlyRequestDto;
import fit.iuh.evaluation.dto.PeriodResponseDto;
import fit.iuh.evaluation.dto.UpdatePeriodRequestDto;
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

import java.util.Date;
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

    @Override
    @Transactional
    public PeriodResponseDto endStageEarly(String periodId, EndStageEarlyRequestDto request, String actorId) {
        EvaluationPeriod period = getPeriodById(periodId);
        Date now = new Date();
        String stage = request != null && request.getStage() != null ? request.getStage().trim() : "";
        String action = request != null && request.getAction() != null ? request.getAction().trim() : "END_STAGE";
        String targetStage = request != null && request.getTargetStage() != null ? request.getTargetStage().trim() : null;

        if ("REOPEN_STAGE".equalsIgnoreCase(action) || stage.startsWith("REOPEN")) {
            // Khôi phục / mở lại giai đoạn phục vụ kiểm thử hoặc điều chỉnh
            if ("STAGE_1_INDIVIDUAL".equalsIgnoreCase(stage) || "REOPEN_STAGE_1".equalsIgnoreCase(stage)) {
                // Mở lại GĐ 1: gia hạn hạn nộp cá nhân 7 ngày tính từ bây giờ
                period.setPersonalDeadline(new Date(now.getTime() + 7L * 24 * 3600 * 1000));
                if (period.getUnitDeadline() == null || period.getUnitDeadline().before(period.getPersonalDeadline())) {
                    period.setUnitDeadline(new Date(now.getTime() + 14L * 24 * 3600 * 1000));
                }
                if (period.getEndDate() == null || period.getEndDate().before(period.getUnitDeadline())) {
                    period.setEndDate(new Date(now.getTime() + 21L * 24 * 3600 * 1000));
                }
                period.setStatus(PeriodStatus.OPEN);
                period.setActiveStage("STAGE_1_INDIVIDUAL");
            } else if ("STAGE_3_UNIT_MEETING".equalsIgnoreCase(stage) || "REOPEN_STAGE_3".equalsIgnoreCase(stage)) {
                // Mở lại GĐ 3: gia hạn hạn nộp đơn vị 7 ngày
                period.setUnitDeadline(new Date(now.getTime() + 7L * 24 * 3600 * 1000));
                if (period.getEndDate() == null || period.getEndDate().before(period.getUnitDeadline())) {
                    period.setEndDate(new Date(now.getTime() + 14L * 24 * 3600 * 1000));
                }
                period.setStatus(PeriodStatus.OPEN);
                period.setActiveStage("STAGE_3_UNIT_MEETING");
            }
        } else if ("FAST_FORWARD".equalsIgnoreCase(action) && targetStage != null && !targetStage.isBlank()) {
            period.setActiveStage(targetStage);
            switch (targetStage) {
                case "STAGE_1_INDIVIDUAL" -> {
                    period.setPersonalDeadline(new Date(now.getTime() + 7L * 24 * 3600 * 1000));
                    period.setStatus(PeriodStatus.OPEN);
                }
                case "STAGE_2_PARTY_REVIEW", "STAGE_3_UNIT_MEETING" -> {
                    period.setPersonalDeadline(new Date(now.getTime() - 1000));
                    if (period.getUnitDeadline() == null || period.getUnitDeadline().before(now)) {
                        period.setUnitDeadline(new Date(now.getTime() + 7L * 24 * 3600 * 1000));
                    }
                    period.setStatus(PeriodStatus.OPEN);
                }
                case "STAGE_4_COUNCIL_APPRAISAL" -> {
                    period.setPersonalDeadline(new Date(now.getTime() - 2000));
                    period.setUnitDeadline(new Date(now.getTime() - 1000));
                    if (period.getEndDate() == null || period.getEndDate().before(now)) {
                        period.setEndDate(new Date(now.getTime() + 7L * 24 * 3600 * 1000));
                    }
                    period.setStatus(PeriodStatus.OPEN);
                }
                case "STAGE_5_DECISION_ARCHIVE" -> {
                    period.setPersonalDeadline(new Date(now.getTime() - 3000));
                    period.setUnitDeadline(new Date(now.getTime() - 2000));
                    period.setEndDate(new Date(now.getTime() - 1000));
                    period.setStatus(PeriodStatus.CLOSED);
                }
            }
        } else {
            // Mặc định: Kết thúc giai đoạn sớm
            switch (stage) {
                case "STAGE_1_INDIVIDUAL" -> {
                    // Chốt hạn cá nhân ngay tại thời điểm hiện tại
                    period.setPersonalDeadline(new Date(now.getTime() - 1000));
                    if (period.getUnitDeadline() == null || period.getUnitDeadline().before(now)) {
                        period.setUnitDeadline(new Date(now.getTime() + 10L * 24 * 3600 * 1000));
                    }
                    period.setActiveStage("STAGE_2_PARTY_REVIEW");
                }
                case "STAGE_2_PARTY_REVIEW" -> {
                    // Chuyển sang họp đơn vị & nộp tờ trình
                    period.setActiveStage("STAGE_3_UNIT_MEETING");
                }
                case "STAGE_3_UNIT_MEETING" -> {
                    // Chốt hạn cấp đơn vị ngay tại thời điểm hiện tại
                    period.setUnitDeadline(new Date(now.getTime() - 1000));
                    if (period.getEndDate() == null || period.getEndDate().before(now)) {
                        period.setEndDate(new Date(now.getTime() + 10L * 24 * 3600 * 1000));
                    }
                    period.setActiveStage("STAGE_4_COUNCIL_APPRAISAL");
                }
                case "STAGE_4_COUNCIL_APPRAISAL", "CLOSE_PERIOD" -> {
                    // Chốt toàn bộ đợt đánh giá
                    period.setEndDate(now);
                    period.setStatus(PeriodStatus.CLOSED);
                    period.setActiveStage("STAGE_5_DECISION_ARCHIVE");
                }
                default -> {
                    // Nếu không truyền stage cụ thể, tự động kết thúc stage hiện tại
                    String current = period.getActiveStage();
                    if (current == null || "STAGE_1_INDIVIDUAL".equals(current)) {
                        period.setPersonalDeadline(new Date(now.getTime() - 1000));
                        period.setActiveStage("STAGE_2_PARTY_REVIEW");
                    } else if ("STAGE_2_PARTY_REVIEW".equals(current)) {
                        period.setActiveStage("STAGE_3_UNIT_MEETING");
                    } else if ("STAGE_3_UNIT_MEETING".equals(current)) {
                        period.setUnitDeadline(new Date(now.getTime() - 1000));
                        period.setActiveStage("STAGE_4_COUNCIL_APPRAISAL");
                    } else {
                        period.setEndDate(now);
                        period.setStatus(PeriodStatus.CLOSED);
                        period.setActiveStage("STAGE_5_DECISION_ARCHIVE");
                    }
                }
            }
        }

        EvaluationPeriod updated = periodRepository.save(period);

        try {
            auditLogRepository.save(AuditLog.builder()
                    .actorId(actorId != null ? actorId : "SYSTEM")
                    .actorRole("ADMIN_TCHC")
                    .actionType("END_STAGE_EARLY")
                    .targetEntityType("EvaluationPeriod")
                    .targetEntityId(updated.getId())
                    .status("SUCCESS")
                    .detailsJson(JsonUtils.mapToJson(
                            "stage", stage,
                            "action", action,
                            "activeStage", updated.getActiveStage(),
                            "personalDeadline", updated.getPersonalDeadline() != null ? updated.getPersonalDeadline().toString() : null,
                            "unitDeadline", updated.getUnitDeadline() != null ? updated.getUnitDeadline().toString() : null,
                            "note", request != null ? request.getNote() : null
                    ))
                    .build());
        } catch (Exception logEx) {
            log.warn("Không thể ghi audit log: {}", logEx.getMessage());
        }

        return toResponseDto(updated);
    }

    @Override
    @Transactional
    public PeriodResponseDto updatePeriod(String periodId, UpdatePeriodRequestDto request, String actorId) {
        EvaluationPeriod period = getPeriodById(periodId);
        if (request.getName() != null && !request.getName().isBlank()) {
            period.setName(request.getName());
        }
        if (request.getStartDate() != null) {
            period.setStartDate(request.getStartDate());
        }
        if (request.getPersonalDeadline() != null) {
            period.setPersonalDeadline(request.getPersonalDeadline());
        }
        if (request.getUnitDeadline() != null) {
            period.setUnitDeadline(request.getUnitDeadline());
        }
        if (request.getEndDate() != null) {
            period.setEndDate(request.getEndDate());
        }
        if (request.getStatus() != null) {
            period.setStatus(request.getStatus());
        }
        if (request.getActiveStage() != null && !request.getActiveStage().isBlank()) {
            period.setActiveStage(request.getActiveStage());
        }

        EvaluationPeriod updated = periodRepository.save(period);

        try {
            auditLogRepository.save(AuditLog.builder()
                    .actorId(actorId != null ? actorId : "SYSTEM")
                    .actorRole("ADMIN_TCHC")
                    .actionType("UPDATE_PERIOD_DETAILS")
                    .targetEntityType("EvaluationPeriod")
                    .targetEntityId(updated.getId())
                    .status("SUCCESS")
                    .detailsJson(JsonUtils.mapToJson("academicYear", updated.getAcademicYear(), "activeStage", updated.getActiveStage()))
                    .build());
        } catch (Exception logEx) {
            log.warn("Không thể ghi audit log: {}", logEx.getMessage());
        }

        return toResponseDto(updated);
    }

    private PeriodResponseDto toResponseDto(EvaluationPeriod p) {
        String stage = p.getActiveStage();
        if (stage == null || stage.isBlank()) {
            Date now = new Date();
            if (p.getStatus() == PeriodStatus.CLOSED) {
                stage = "STAGE_5_DECISION_ARCHIVE";
            } else if (p.getPersonalDeadline() != null && now.before(p.getPersonalDeadline())) {
                stage = "STAGE_1_INDIVIDUAL";
            } else if (p.getUnitDeadline() != null && now.before(p.getUnitDeadline())) {
                stage = "STAGE_3_UNIT_MEETING";
            } else {
                stage = "STAGE_4_COUNCIL_APPRAISAL";
            }
        }

        return PeriodResponseDto.builder()
                .id(p.getId())
                .academicYear(p.getAcademicYear())
                .name(p.getName())
                .startDate(p.getStartDate())
                .personalDeadline(p.getPersonalDeadline())
                .unitDeadline(p.getUnitDeadline())
                .endDate(p.getEndDate())
                .status(p.getStatus())
                .activeStage(stage)
                .createdAt(p.getCreatedAt())
                .build();
    }
}
