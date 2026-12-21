package fit.iuh.innovation.service.innovation;

import fit.iuh.innovation.dto.request.innovation.InnovationRoundCreationRequest;
import fit.iuh.innovation.dto.response.InnovationOperationWindowResponse;
import fit.iuh.innovation.dto.response.InnovationRoundCreationResponse;
import fit.iuh.innovation.dto.response.InnovationRoundResponse;
import fit.iuh.shared.dto.response.PageResponse;
import org.springframework.data.domain.Pageable;

public interface InnovationRoundService {
    InnovationOperationWindowResponse getOperationWindow(String innovationRoundId);

    InnovationRoundCreationResponse createInnovationRound(InnovationRoundCreationRequest request);

    PageResponse<InnovationRoundResponse> getAll(
            String keyword, String status, String year, Boolean active, Pageable pageable);

    InnovationRoundCreationResponse getInnovationRoundDetail(String innovationRoundId);

    void deleteInnovationRound(String innovationRoundId);

    InnovationRoundCreationResponse updateInnovationRound(
            String innovationRoundId, InnovationRoundCreationRequest request);

    InnovationRoundCreationResponse activateInnovationRound(String innovationRoundId);

    /** QLKH chuyển đợt sang giai đoạn kế tiếp ngay hôm nay. */
    InnovationRoundCreationResponse advancePhase(String innovationRoundId);

    /**
     * Mẫu 4 / Mẫu 5 (danh sách công bố) của đợt — sao chép từ thư viện nếu đợt chưa có. Trả id mẫu.
     */
    String announcementTemplate(String innovationRoundId, String templateType);
}
