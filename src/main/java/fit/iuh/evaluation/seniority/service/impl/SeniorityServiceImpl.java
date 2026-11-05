package fit.iuh.evaluation.seniority.service.impl;

import fit.iuh.evaluation.audit.AuditLogService;
import fit.iuh.evaluation.seniority.dto.SeniorityCalculationResultDto;
import fit.iuh.evaluation.seniority.dto.ServicePeriodDto;
import fit.iuh.evaluation.seniority.entity.ServicePeriod;
import fit.iuh.evaluation.seniority.entity.enums.ServicePeriodType;
import fit.iuh.evaluation.seniority.repository.ServicePeriodRepository;
import fit.iuh.evaluation.seniority.service.SeniorityService;
import fit.iuh.evaluation.seniority.util.SeniorityCalculationHelper;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.repository.user.UserRepository;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Date;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Slf4j
public class SeniorityServiceImpl implements SeniorityService {

    ServicePeriodRepository servicePeriodRepository;
    UserRepository userRepository;
    AuditLogService auditLogService;

    @Override
    @Transactional(readOnly = true)
    public SeniorityCalculationResultDto calculateSeniority(String userIdentifier, LocalDate calculationDate) {
        User user = findUser(userIdentifier);
        List<ServicePeriod> periods = servicePeriodRepository.findByUserIdOrderByStartDateAsc(user.getId());

        // Nếu user chưa có bản ghi nào, kiểm tra theo personalId
        if (periods.isEmpty() && user.getPersonalId() != null) {
            periods = servicePeriodRepository.findByPersonalIdOrderByStartDateAsc(user.getPersonalId());
        }

        String deptName = user.getDepartment() != null ? user.getDepartment().getDepartmentName() : "";
        boolean isHazardous = Boolean.TRUE.equals(user.getIsHazardousJob());

        return SeniorityCalculationHelper.calculateSeniority(
                user.getId(),
                user.getPersonalId(),
                user.getFullName(),
                deptName,
                isHazardous,
                periods,
                calculationDate != null ? calculationDate : LocalDate.now()
        );
    }

    @Override
    @Transactional(readOnly = true)
    public List<ServicePeriodDto> getServicePeriods(String userIdentifier) {
        User user = findUser(userIdentifier);
        List<ServicePeriod> periods = servicePeriodRepository.findByUserIdOrderByStartDateAsc(user.getId());
        if (periods.isEmpty() && user.getPersonalId() != null) {
            periods = servicePeriodRepository.findByPersonalIdOrderByStartDateAsc(user.getPersonalId());
        }
        return periods.stream().map(this::toDto).collect(Collectors.toList());
    }

    @Override
    @Transactional
    public ServicePeriodDto addServicePeriod(ServicePeriodDto dto, String actorId) {
        User user = findUser(dto.getUserId() != null ? dto.getUserId() : dto.getPersonalId());

        ServicePeriod period = ServicePeriod.builder()
                .userId(user.getId())
                .personalId(user.getPersonalId())
                .organizationName(dto.getOrganizationName() != null ? dto.getOrganizationName() : "Trường ĐH Công nghiệp TP.HCM")
                .departmentName(dto.getDepartmentName())
                .positionTitle(dto.getPositionTitle())
                .startDate(dto.getStartDate() != null ? LocalDate.parse(dto.getStartDate()) : LocalDate.now())
                .endDate(dto.getEndDate() != null && !dto.getEndDate().isBlank() ? LocalDate.parse(dto.getEndDate()) : null)
                .periodType(dto.getPeriodType() != null ? dto.getPeriodType() : ServicePeriodType.WORKING)
                .isHazardous(Boolean.TRUE.equals(dto.getIsHazardous()))
                .notes(dto.getNotes())
                .createdAt(new Date())
                .updatedAt(new Date())
                .build();

        ServicePeriod saved = servicePeriodRepository.save(period);

        auditLogService.logAction(actorId, "COUNCIL_ADMIN", "ADD_SERVICE_PERIOD",
                "ees_service_periods", saved.getId(), null, null,
                String.format("{\"userId\":\"%s\",\"type\":\"%s\"}", user.getId(), saved.getPeriodType()));

        return toDto(saved);
    }

    @Override
    @Transactional
    public void deleteServicePeriod(String id, String actorId) {
        servicePeriodRepository.deleteById(id);
        auditLogService.logAction(actorId, "COUNCIL_ADMIN", "DELETE_SERVICE_PERIOD",
                "ees_service_periods", id, null, null, "{\"deleted\":true}");
    }

    @Override
    @Transactional
    public void seedSampleSeniorityData(String userIdentifier, String actorId) {
        User user = findUser(userIdentifier);
        servicePeriodRepository.deleteByUserId(user.getId());

        // Tạo chuỗi thâm niên 16 năm thực tế cho TS. Nguyễn Văn Giảng (từ 01/09/2010 đến nay)
        // Kèm 1 giai đoạn nghỉ không lương 6 tháng (01/01/2016 -> 30/06/2016)
        // Kèm 1 giai đoạn đi học tiến sĩ (vẫn tính thâm niên) (01/09/2016 -> 31/08/2020)
        List<ServicePeriod> samplePeriods = List.of(
                ServicePeriod.builder()
                        .userId(user.getId())
                        .personalId(user.getPersonalId())
                        .organizationName("Trường Đại học Công nghiệp TP.HCM")
                        .departmentName("Khoa Công nghệ Thông tin")
                        .positionTitle("Giảng viên tập sự")
                        .startDate(LocalDate.of(2010, 9, 1))
                        .endDate(LocalDate.of(2015, 12, 31))
                        .periodType(ServicePeriodType.WORKING)
                        .isHazardous(false)
                        .notes("Giai đoạn giảng dạy chính thức")
                        .build(),
                ServicePeriod.builder()
                        .userId(user.getId())
                        .personalId(user.getPersonalId())
                        .organizationName("Trường Đại học Công nghiệp TP.HCM")
                        .departmentName("Khoa Công nghệ Thông tin")
                        .positionTitle("Giảng viên")
                        .startDate(LocalDate.of(2016, 1, 1))
                        .endDate(LocalDate.of(2016, 6, 30))
                        .periodType(ServicePeriodType.UNPAID_LEAVE)
                        .isHazardous(false)
                        .notes("Nghỉ việc riêng không hưởng lương (trừ thâm niên)")
                        .build(),
                ServicePeriod.builder()
                        .userId(user.getId())
                        .personalId(user.getPersonalId())
                        .organizationName("Đại học Quốc gia TP.HCM")
                        .departmentName("Khoa Công nghệ Thông tin")
                        .positionTitle("Nghiên cứu sinh")
                        .startDate(LocalDate.of(2016, 9, 1))
                        .endDate(LocalDate.of(2020, 8, 31))
                        .periodType(ServicePeriodType.STUDY_ABROAD)
                        .isHazardous(false)
                        .notes("Cử đi đào tạo Tiến sĩ (vẫn tính thâm niên)")
                        .build(),
                ServicePeriod.builder()
                        .userId(user.getId())
                        .personalId(user.getPersonalId())
                        .organizationName("Trường Đại học Công nghiệp TP.HCM")
                        .departmentName("Khoa Công nghệ Thông tin")
                        .positionTitle("Giảng viên chính")
                        .startDate(LocalDate.of(2020, 9, 1))
                        .endDate(LocalDate.now())
                        .periodType(ServicePeriodType.WORKING)
                        .isHazardous(false)
                        .notes("Giảng dạy và NCKH tại Bộ môn Công nghệ phần mềm")
                        .build()
        );

        servicePeriodRepository.saveAll(samplePeriods);

        auditLogService.logAction(actorId, "SYSTEM", "SEED_SENIORITY_DATA",
                "ees_service_periods", user.getId(), null, null, "{\"periodsCount\":4}");
    }

    private User findUser(String identifier) {
        return userRepository.findById(identifier)
                .or(() -> userRepository.findByPersonalId(identifier))
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED, "Không tìm thấy người dùng: " + identifier));
    }

    private ServicePeriodDto toDto(ServicePeriod p) {
        return ServicePeriodDto.builder()
                .id(p.getId())
                .userId(p.getUserId())
                .personalId(p.getPersonalId())
                .organizationName(p.getOrganizationName())
                .departmentName(p.getDepartmentName())
                .positionTitle(p.getPositionTitle())
                .startDate(p.getStartDate() != null ? p.getStartDate().toString() : null)
                .endDate(p.getEndDate() != null ? p.getEndDate().toString() : null)
                .periodType(p.getPeriodType())
                .isHazardous(p.getIsHazardous())
                .notes(p.getNotes())
                .build();
    }
}
