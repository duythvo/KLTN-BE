package fit.iuh.evaluation.seniority.service;

import fit.iuh.evaluation.seniority.dto.SeniorityCalculationResultDto;
import fit.iuh.evaluation.seniority.dto.ServicePeriodDto;

import java.time.LocalDate;
import java.util.List;

public interface SeniorityService {

    SeniorityCalculationResultDto calculateSeniority(String userId, LocalDate calculationDate);

    List<ServicePeriodDto> getServicePeriods(String userId);

    ServicePeriodDto addServicePeriod(ServicePeriodDto dto, String actorId);

    void deleteServicePeriod(String id, String actorId);

    void seedSampleSeniorityData(String userId, String actorId);
}

