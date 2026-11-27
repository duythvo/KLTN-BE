package fit.iuh.evaluation.service;

import fit.iuh.evaluation.dto.EmulationDossierRequestDto;
import fit.iuh.evaluation.dto.EmulationDossierResponseDto;

import java.util.List;

public interface EmulationDossierService {

    EmulationDossierResponseDto getDossier(String periodId, String departmentId, String actorPersonalId);

    EmulationDossierResponseDto saveDraft(EmulationDossierRequestDto request, String actorPersonalId);

    EmulationDossierResponseDto submitDossier(EmulationDossierRequestDto request, String actorPersonalId);

    /** Ghi nhận file bộ hồ sơ đã nộp (chỉ thêm mã còn thiếu). */
    java.util.Map<String, String> addArchivedFiles(String dossierId, java.util.Map<String, String> files);

    EmulationDossierResponseDto approveDossier(String id, String councilNote, String actorPersonalId);

    EmulationDossierResponseDto returnDossier(String id, String reason, String actorPersonalId);

    /** GĐ4 Công bố: Hội đồng trường chốt khoa (duyệt / từ chối) — ghi lịch sử với ngày quyết định {@code day}. */
    void applySchoolDecision(String dossierId, boolean approved, java.time.LocalDate day, String by);

    List<EmulationDossierResponseDto> getDossiersByPeriod(String periodId);






    /** Danh sách nhận xét của lãnh đạo (Mẫu 01/02 III): ý kiến tập thể tự sinh từ vòng 1 + nhận xét đã lưu. */
    java.util.Map<String, Object> getLeaderComments(String periodId, String departmentId, String actorPersonalId);

    /** Áp dụng một nhận xét cho nhiều hồ sơ (chỉ Trưởng khoa, sau khi họp xong). */
    java.util.Map<String, Object> applyLeaderComment(String periodId, String departmentId, List<String> evaluationIds, String comment,
                                                    java.util.Map<String, Object> extraValues, String actorPersonalId);
}

