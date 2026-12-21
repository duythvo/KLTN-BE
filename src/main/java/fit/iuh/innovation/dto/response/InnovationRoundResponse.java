package fit.iuh.innovation.dto.response;

import fit.iuh.innovation.entity.enums.InnovationRoundStatus;
import java.util.Date;

/** Thông tin tóm tắt của một đợt sáng kiến cho danh sách. */
public record InnovationRoundResponse(
        String id,
        String name,
        String academicYear,
        Date startDate,
        Date endDate,
        String description,
        Integer phaseCount,
        Integer criteriaCount,
        InnovationRoundStatus innovationRoundStatus) {}
