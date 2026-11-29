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


    /**
     * "Hoàn thành & tiếp tục" sau họp: ghi chữ ký Trưởng đơn vị vào Mẫu 6 của người được bầu CSTĐCS — chữ ký ký tại chỗ
     * ({@code signature}), không gửi thì dùng chữ ký Profile; không có cả hai → chặn.
     */
    String completeMeeting(String periodId, String departmentId, String signature, String actorId);
    /** Bằng tỷ lệ ở suất cuối (không bật vòng 3, hoặc vòng 3 vẫn bằng): Trưởng khoa chọn đủ số người (bắt buộc lý do). */
    VoteSessionResponseDto pickTiedCstdcs(String periodId, String departmentId, java.util.Collection<String> evaluationIds, String reason, String actorId);
    /**
     * Sau vòng bầu CSTĐCS: Trưởng khoa đề nghị thêm người > 50% phiếu nhưng ngoài suất 15% (add = true, bắt buộc lý do; không giới hạn
     * số người) hoặc bỏ đề nghị vượt trần (add = false). Hồ sơ đơn vị phải còn sửa được; nộp sẽ bắt giải trình vượt trần.
     */
    VoteSessionResponseDto overCeilingCstdcs(String periodId, String departmentId, String evaluationId, boolean add, String reason, String actorId);

    /** Người đăng ký CSTĐCS: còn đủ điều kiện sau họp không (mức đơn vị chốt + điểm tháng thật), kèm lý do. */
    record CstdcsPreviewItem(String evaluationId, String fullName, String unitRating, boolean eligible, java.util.List<String> reasons) {}

    java.util.List<CstdcsPreviewItem> cstdcsPreview(String periodId, String departmentId);

    VoteSessionResponseDto currentUnitSession(String periodId, String departmentId, fit.iuh.evaluation.voting.entity.enums.VoteSessionKind kind, String actorId);

    fit.iuh.evaluation.entity.PersonalEvaluation rerate(String evaluationId, fit.iuh.evaluation.engine.enums.AnnualEvaluationRating rating, String note, String actorId);

    List<VoteSessionResponseDto> openForMe(String actorId);

    // ── Bình xét online (2026-11-25): Trưởng khoa đặt lịch, hệ thống tự mở / đóng các vòng ──

    /** Lịch bỏ phiếu của đơn vị: vòng 1 (xếp loại), vòng 2 (CSTĐCS), vòng 3 tuỳ chọn (bầu lại khi bằng phiếu ở suất cuối). */
    record UnitVoteSchedule(java.util.Date round1Start, java.util.Date round1End, java.util.Date round2Start, java.util.Date round2End,
                            boolean round3Enabled, java.util.Date round3Start, java.util.Date round3End) {}

    /** Lịch + khung giai đoạn bình xét (hạn duyệt hồ sơ → hạn đơn vị); pendingRerates = số người chờ xếp loại lại trước vòng 2. */
    record UnitVoteScheduleView(UnitVoteSchedule schedule, java.util.Date windowStart, java.util.Date windowEnd, int pendingRerates,
                                boolean editable) {}

    /** Xem lịch (và chạy các vòng đã tới giờ). */
    UnitVoteScheduleView unitSchedule(String periodId, String departmentId);

    /** Trưởng khoa đặt / sửa lịch: vòng đã mở giữ nguyên giờ; mỗi vòng kết thúc sau khi bắt đầu, nối tiếp nhau, trong giai đoạn bình xét. */
    UnitVoteScheduleView saveUnitSchedule(String periodId, String departmentId, UnitVoteSchedule schedule, String actorId);

    /** Tác vụ định kỳ: mở / đóng các vòng tới giờ của mọi đơn vị đã đặt lịch. */
    void advanceUnitSchedules();
}
