package fit.iuh.evaluation.service;

import fit.iuh.evaluation.dto.*;

import java.util.List;

public interface CouncilAppraisalService {

    /**
     * Thẩm định cuốn chiếu hồ sơ thi đua của đơn vị (Duyệt, Trả về, Chấp thuận đặc cách).
     */
    CouncilReviewResponseDto reviewDossier(CouncilReviewRequestDto request, String actorPersonalId);

}

