package fit.iuh.evaluation.service;

import fit.iuh.evaluation.dto.*;

import java.util.List;

public interface CouncilAppraisalService {

    /**
     * Bảng tổng hợp thẩm định toàn trường & Kiểm soát trần 20% CSTĐCS (Chức năng 4.1).
     */
    CouncilAppraisalSummaryDto getAppraisalSummary(String periodId);

    /**
     * Thẩm định cuốn chiếu hồ sơ thi đua của đơn vị (Duyệt, Trả về, Chấp thuận đặc cách).
     */
    CouncilReviewResponseDto reviewDossier(CouncilReviewRequestDto request, String actorPersonalId);

    /**
     * Nhập kết quả bỏ phiếu giấy của Hội đồng Thi đua cấp Trường (Paper Ballot Fallback).
     */
    List<PaperBallotResultDto> recordPaperBallotResults(String periodId, List<PaperBallotResultDto> items, String actorPersonalId);

    /**
     * Lấy danh sách kết quả bỏ phiếu giấy của đợt.
     */
    List<PaperBallotResultDto> getPaperBallotResults(String periodId);

    /**
     * Ban hành Quyết định khen thưởng năm học và công bố kết quả (Chức năng 4.2).
     */
    EmulationDecisionResponseDto issueEmulationDecision(EmulationDecisionRequestDto request, String actorPersonalId);

    /**
     * Lấy Quyết định khen thưởng của đợt (nếu đã ban hành).
     */
    EmulationDecisionResponseDto getEmulationDecision(String periodId);
}

