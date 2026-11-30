package fit.iuh.evaluation.service;

import fit.iuh.evaluation.entity.EmulationDossier;
import fit.iuh.evaluation.entity.enums.EmulationDossierStatus;
import fit.iuh.evaluation.entity.enums.PersonalEvaluationStatus;
import fit.iuh.evaluation.policy.EvaluationAccessPolicy;
import fit.iuh.evaluation.repository.EmulationDossierRepository;
import fit.iuh.evaluation.repository.PersonalEvaluationRepository;
import fit.iuh.shared.entity.Department;
import fit.iuh.shared.repository.department.DepartmentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.Comparator;
import java.util.Date;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Lịch sử hồ sơ đã nộp qua các đợt: hồ sơ đơn vị (trưởng đơn vị — đơn vị mình; TC-HC — mọi đơn vị) và hồ sơ cá nhân của chính mình. */
public interface SubmittedDossierService {
    public record UnitItem(String periodId, String periodName, String academicYear, String periodStatus,
                           String departmentId, String departmentName, String status, Date submittedAt) {}

    public record PersonalItem(String evaluationId, String periodId, String periodName, String academicYear,
                               String periodStatus, String status, Date submittedAt,
                               /** File đã lưu lúc đơn vị nộp: MAU_0102, MAU_06 -> object key (trống nếu đơn vị chưa nộp / chưa lưu). */
                               Map<String, String> files) {}

    List<UnitItem> units();
    List<PersonalItem> mine();
}
