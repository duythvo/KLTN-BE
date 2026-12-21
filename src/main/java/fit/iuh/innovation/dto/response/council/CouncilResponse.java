package fit.iuh.innovation.dto.response.council;

import fit.iuh.innovation.entity.enums.CouncilStatus;
import fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum;
import java.util.Date;
import java.util.List;

/** Thông tin hội đồng trả về cho giao diện (kèm thành viên và tiến độ). */
public record CouncilResponse(
        String id,
        String code,
        String name,
        Date finishAt,
        ReviewCouncilLevelEnum reviewCouncilLevel,
        CouncilStatus status,
        String departmentId,
        String departmentName,
        String roundId,
        String roundName,
        String createdBy,
        String updatedBy,
        List<CouncilMemberResponse> members,
        int assignedInnovationsCount,
        Date createdAt,
        Date startDate,
        Date endDate,
        CouncilProgress progress) {
    public CouncilResponse withProgress(CouncilProgress progress) {
        return new CouncilResponse(
                id,
                code,
                name,
                finishAt,
                reviewCouncilLevel,
                status,
                departmentId,
                departmentName,
                roundId,
                roundName,
                createdBy,
                updatedBy,
                members,
                assignedInnovationsCount,
                createdAt,
                startDate,
                endDate,
                progress);
    }

    public CouncilResponse(
            String id,
            String code,
            String name,
            Date finishAt,
            ReviewCouncilLevelEnum reviewCouncilLevel,
            CouncilStatus status,
            String departmentId,
            String departmentName,
            String roundId,
            String roundName,
            String createdBy,
            String updatedBy,
            List<CouncilMemberResponse> members,
            int assignedInnovationsCount,
            Date createdAt,
            Date startDate,
            Date endDate) {
        this(
                id,
                code,
                name,
                finishAt,
                reviewCouncilLevel,
                status,
                departmentId,
                departmentName,
                roundId,
                roundName,
                createdBy,
                updatedBy,
                members,
                assignedInnovationsCount,
                createdAt,
                startDate,
                endDate,
                null);
    }

    public CouncilResponse(
            String id,
            String code,
            String name,
            Date finishAt,
            ReviewCouncilLevelEnum reviewCouncilLevel,
            CouncilStatus status,
            String departmentId,
            String departmentName,
            String roundId,
            String roundName,
            String createdBy,
            String updatedBy,
            List<CouncilMemberResponse> members,
            int assignedInnovationsCount,
            Date createdAt) {
        this(
                id,
                code,
                name,
                finishAt,
                reviewCouncilLevel,
                status,
                departmentId,
                departmentName,
                roundId,
                roundName,
                createdBy,
                updatedBy,
                members,
                assignedInnovationsCount,
                createdAt,
                null,
                null);
    }
}
