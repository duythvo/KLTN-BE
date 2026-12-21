package fit.iuh.innovation.dto.response.council;

/** Tổng hợp điểm của một sáng kiến trong hội đồng: điểm trung bình, số phiếu, tổng điểm. */
public record CouncilResultResponse(
        String innovationId,
        String innovationName,
        Double averageScore,
        Long scoreCount,
        Integer totalScore) {}
