package fit.iuh.innovation.dto.response.council;

public record CouncilResultResponse(
        String innovationId,
        String innovationName,
        Double averageScore,
        Long scoreCount,
        Integer totalScore
) {
}