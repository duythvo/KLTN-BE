package fit.iuh.innovation.dto.response.innovation;

import fit.iuh.innovation.entity.enums.InnovationStatus;
import java.util.Date;

/** Một dòng danh sách sáng kiến dạng cũ (hiện không còn dùng). */
public record InnovationListResponse(
        String id,
        String innovationName,
        String authorName,
        String academicYear,
        String innovationRoundName,
        InnovationStatus status,
        boolean isCoAuthor,
        boolean isScore,
        Date createdAt,
        Date updatedAt) {}
