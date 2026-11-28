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
@Service
@RequiredArgsConstructor
public class SubmittedDossierService {
    private final EmulationDossierRepository dossiers;
    private final PersonalEvaluationRepository evaluations;
    private final DepartmentRepository departments;
    private final EvaluationAccessPolicy access;
    /** Bộ hồ sơ đã chốt (C2): tài liệu chưa có file vẫn tải được qua "doc:&lt;hồ sơ&gt;/&lt;mã&gt;". */
    private final fit.iuh.evaluation.archive.DossierSnapshotRepository snapshots;

    /** Đã ký nộp; RETURNED = Hội đồng trường từ chối (GĐ4 Công bố, không nộp lại) — bộ hồ sơ vẫn là hồ sơ đã nộp. */
    private static final Set<EmulationDossierStatus> SUBMITTED = EnumSet.of(EmulationDossierStatus.SUBMITTED,
            EmulationDossierStatus.PENDING_COUNCIL_EXCEPTION, EmulationDossierStatus.COUNCIL_APPROVED, EmulationDossierStatus.RETURNED);
    private static final Set<PersonalEvaluationStatus> NOT_SUBMITTED = EnumSet.of(PersonalEvaluationStatus.DRAFT, PersonalEvaluationStatus.RETURNED);

    public record UnitItem(String periodId, String periodName, String academicYear, String periodStatus,
                           String departmentId, String departmentName, String status, Date submittedAt) {}

    public record PersonalItem(String evaluationId, String periodId, String periodName, String academicYear,
                               String periodStatus, String status, Date submittedAt,
                               /** File đã lưu lúc đơn vị nộp: MAU_0102, MAU_03 (nhận xét chi bộ, chỉ Đảng viên quản lý), MAU_06 -> object key (trống nếu đơn vị chưa nộp / chưa lưu). */
                               Map<String, String> files) {}

    @Transactional(readOnly = true)
    public List<UnitItem> units() {
        List<EmulationDossier> list;
        if (access.isSchool()) list = dossiers.findAll();
        else {
            String dept = EvaluationAccessPolicy.departmentOf(access.currentUser());
            list = dept == null ? List.of() : dossiers.findByDepartmentId(dept);
        }
        Map<String, String> names = departments.findAll().stream()
                .collect(Collectors.toMap(Department::getId, d -> d.getDepartmentName() == null ? "" : d.getDepartmentName(), (a, b) -> a));
        return list.stream().filter(d -> SUBMITTED.contains(d.getStatus()))
                .map(d -> new UnitItem(d.getPeriod().getId(), d.getPeriod().getName(), d.getPeriod().getAcademicYear(),
                        String.valueOf(d.getPeriod().getStatus()), d.getDepartmentId(), names.getOrDefault(d.getDepartmentId(), ""),
                        d.getStatus().name(), d.getSubmittedAt()))
                .sorted(Comparator.comparing(UnitItem::academicYear, Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(UnitItem::departmentName))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<PersonalItem> mine() {
        var me = access.currentUser();
        String dept = EvaluationAccessPolicy.departmentOf(me);
        return evaluations.findByUserIdOrderByCreatedAtDesc(me.getId()).stream()
                // chỉ hồ sơ đã vào danh sách bình xét (không lưu hồ sơ chưa được chi bộ nhận xét / bị loại khi chốt danh sách)
                .filter(e -> e.getStatus() != null && e.getStatus().isApprovedForEmulation())
                .map(e -> new PersonalItem(e.getId(), e.getPeriod().getId(), e.getPeriod().getName(), e.getPeriod().getAcademicYear(),
                        String.valueOf(e.getPeriod().getStatus()), e.getStatus().name(), e.getSubmittedAt(), myFiles(e.getPeriod().getId(), dept, e.getId())))
                .toList();
    }

    /** Hồ sơ của chính mình trong bộ hồ sơ đơn vị đã lưu (không gồm nhận xét chi bộ Mẫu 03). */
    private Map<String, String> myFiles(String periodId, String dept, String evaluationId) {
        if (dept == null) return Map.of();
        var d = dossiers.findByPeriodIdAndDepartmentId(periodId, dept).filter(x -> SUBMITTED.contains(x.getStatus())).orElse(null);
        if (d == null) return Map.of();
        var all = fit.iuh.evaluation.service.impl.EmulationDossierServiceImpl.archivedFiles(d);
        Map<String, String> out = new java.util.LinkedHashMap<>();
        var chot = new java.util.HashSet<>(snapshots.findKeysByDossierId(d.getId()));
        for (String k : List.of("MAU_0102", "MAU_03", "MAU_06")) {
            String doc = k + ":" + evaluationId;
            if (all.containsKey(doc)) out.put(k, all.get(doc));
            else if (chot.contains(doc)) out.put(k, "doc:" + d.getId() + "/" + doc); // tải qua /emulation-dossiers/{id}/documents
        }
        return out;
    }
}
