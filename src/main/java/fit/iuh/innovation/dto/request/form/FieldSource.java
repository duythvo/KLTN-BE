package fit.iuh.innovation.dto.request.form;

import java.util.List;

/** Cấu hình nguồn dữ liệu (tùy chọn); trường thường giữ nguyên schema. */
public record FieldSource(
        String kind,
        String key,
        String templateId,
        List<String> paths,
        String displayFormat,
        List<String> statuses,
        Boolean isScore,
        String roundId,
        String criterionId,
        /**
         * kind "system": tham số của mục trong danh mục nguồn (vd. tiêu đề, giai đoạn, phạm vi,
         * dạng dữ liệu trả về của danh sách khen thưởng).
         */
        java.util.Map<String, String> params) {
    public FieldSource(
            String kind,
            String key,
            String templateId,
            List<String> paths,
            String displayFormat,
            List<String> statuses,
            Boolean isScore,
            String roundId,
            String criterionId) {
        this(
                kind,
                key,
                templateId,
                paths,
                displayFormat,
                statuses,
                isScore,
                roundId,
                criterionId,
                null);
    }
}
