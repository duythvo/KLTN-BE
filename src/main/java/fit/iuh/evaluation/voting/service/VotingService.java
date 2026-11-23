package fit.iuh.evaluation.voting.service;

import fit.iuh.evaluation.voting.dto.*;

import java.util.List;

public interface VotingService {

    /** Họp đơn vị xong: vòng 2 (và bầu lại) đã đóng, hoặc vòng 1 đã đóng mà không ai đủ điều kiện CSTĐCS (H11). */
    boolean meetingFinished(String periodId, String departmentId);

    // PHASE-15 ②: Hội đồng TĐKT trường
    VoteSessionResponseDto startSchoolSession(String periodId, fit.iuh.evaluation.voting.entity.enums.VoteSessionKind kind, int durationMinutes,
                                             int attendeeCount, String actorId);
    VoteSessionResponseDto recordPaperSchoolResult(String periodId, fit.iuh.evaluation.voting.entity.enums.VoteSessionKind kind, int attendeeCount,
                                                  java.util.Map<String, Integer> agreeByEvaluationId, String actorId);
    VoteSessionResponseDto currentSchoolSession(String periodId, fit.iuh.evaluation.voting.entity.enums.VoteSessionKind kind, String actorId);
    /** Xong khi không có ứng viên / không còn suất, hoặc đã đóng vòng Hội đồng và không còn ai bằng phiếu. */
    boolean schoolVoteFinished(String periodId);

    VoteSessionResponseDto createSession(CreateVoteSessionRequest request, String actorId);

    List<VoteSessionResponseDto> getSessions(String periodId, String actorId);

    VoteSessionResponseDto getSessionDetail(String sessionId, String actorId);

    VoteSessionResponseDto openSession(String sessionId, String actorId);

    VoteSessionResponseDto closeSession(String sessionId, String actorId);

    VoteSessionResponseDto publishResults(String sessionId, String actorId);

    void submitBallot(String sessionId, SubmitBallotRequest request, String voterId);

    VoteSessionResponseDto simulateCouncilVotes(String sessionId, String actorId);

    VotingResultsSummaryDto getResultsSummary(String sessionId, String actorId);

    /** Opens (or returns the running) unit vote of a faculty for a period; candidates are its staff declaring CSTĐCS. */
    /** Mở vòng họp đơn vị; attendeeCount = số người dự họp (mẫu số tỷ lệ biểu quyết, PHASE-10 S2-D2). */
    VoteSessionResponseDto startUnitSession(String periodId, String departmentId, fit.iuh.evaluation.voting.entity.enums.VoteSessionKind kind,
                                            int durationMinutes, Integer attendeeCount, String actorId);

    /** Giữ cho mã cũ (test): chưa nhập số người dự họp thì tính trên số người đã bỏ phiếu. */
    default VoteSessionResponseDto startUnitSession(String periodId, String departmentId, fit.iuh.evaluation.voting.entity.enums.VoteSessionKind kind,
                                                    int durationMinutes, String actorId) {
        return startUnitSession(periodId, departmentId, kind, durationMinutes, null, actorId);
    }

    /** Cập nhật số người dự họp khi phiên đơn vị đang mở. */
    VoteSessionResponseDto updateAttendees(String sessionId, int attendeeCount, String actorId);

    /** Họp trực tiếp bằng phiếu giấy: nhập số người dự họp và số phiếu đồng ý của từng người (S2-D3). */
    VoteSessionResponseDto recordPaperUnitResult(String periodId, String departmentId, fit.iuh.evaluation.voting.entity.enums.VoteSessionKind kind,
                                                 int attendeeCount, java.util.Map<String, Integer> agreeByEvaluationId, java.util.Collection<String> presentEvaluationIds, String actorId);

    /** Bằng phiếu ở ngưỡng chỉ tiêu CSTĐCS: chủ trì chọn đủ số người còn lại. */
    /** Huỷ vòng họp gần nhất để làm lại (PHASE-12 H8). */
    VoteSessionResponseDto cancelUnitSession(String sessionId, String reason, String actorId);
    /** Phòng bỏ phiếu: vòng đơn vị đang mở theo mã QR (chỉ thành viên đơn vị). */
    VoteSessionResponseDto joinByCode(String code, String actorId);
    /** "Hoàn thành & tiếp tục" sau họp: chép chữ ký Trưởng đơn vị vào Mẫu 6 của người được bầu CSTĐCS (chưa có chữ ký → báo + chặn). */
    String completeMeeting(String periodId, String departmentId, String actorId);
    /** Bầu lại 1 lần vẫn bằng tỷ lệ ở suất cuối: chủ trì chọn đủ số người (bắt buộc lý do, ghi biên bản). */
    VoteSessionResponseDto pickTiedCstdcs(String periodId, String departmentId, java.util.Collection<String> evaluationIds, String reason, String actorId);

    /** Người đăng ký CSTĐCS: còn đủ điều kiện sau họp không (mức đơn vị chốt + điểm tháng thật), kèm lý do. */
    record CstdcsPreviewItem(String evaluationId, String fullName, String unitRating, boolean eligible, java.util.List<String> reasons) {}

    java.util.List<CstdcsPreviewItem> cstdcsPreview(String periodId, String departmentId);

    VoteSessionResponseDto currentUnitSession(String periodId, String departmentId, fit.iuh.evaluation.voting.entity.enums.VoteSessionKind kind, String actorId);

    VoteSessionResponseDto extendUnitSession(String sessionId, int minutes, String actorId);

    fit.iuh.evaluation.entity.PersonalEvaluation rerate(String evaluationId, fit.iuh.evaluation.engine.enums.AnnualEvaluationRating rating, String note, String actorId);

    List<VoteSessionResponseDto> openForMe(String actorId);
}
