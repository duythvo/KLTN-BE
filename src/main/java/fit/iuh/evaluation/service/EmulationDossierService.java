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

    List<EmulationDossierResponseDto> getDossiersByPeriod(String periodId);

    /** PHASE-14: gửi thư ký cuộc họp yêu cầu ký biên bản (Mẫu 2). */
    EmulationDossierResponseDto requestMinutesSignature(String periodId, String departmentId, String actorPersonalId);

    /** Dữ liệu biên bản để thư ký cuộc họp xem trước khi ký. */
    java.util.Map<String, Object> getMinutes(String dossierId, String actorPersonalId);

    /** Lưu phần thông tin cuộc họp (Mẫu 2): thư ký cuộc họp của hồ sơ hoặc vai trò quản lý đơn vị (PHASE-16 D). */
    java.util.Map<String, Object> saveMinutesInfo(String dossierId, java.util.Map<String, String> body, String actorPersonalId);

    java.util.Map<String, Object> signMinutes(String dossierId, String signatureDataUrl, String actorPersonalId);

    java.util.Map<String, Object> rejectMinutes(String dossierId, String reason, String actorPersonalId);

    /** Danh sách nhận xét của lãnh đạo (Mẫu 01/02 III): ý kiến tập thể tự sinh từ vòng 1 + nhận xét đã lưu. */
    java.util.Map<String, Object> getLeaderComments(String periodId, String departmentId, String actorPersonalId);

    /** Áp dụng một nhận xét cho nhiều hồ sơ (chỉ Trưởng khoa, sau khi họp xong). */
    java.util.Map<String, Object> applyLeaderComment(String periodId, String departmentId, List<String> evaluationIds, String comment, String actorPersonalId);
}

