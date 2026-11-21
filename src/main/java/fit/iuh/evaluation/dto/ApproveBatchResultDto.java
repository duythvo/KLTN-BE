package fit.iuh.evaluation.dto;

import lombok.*;
import lombok.experimental.FieldDefaults;

import java.util.List;

/** Kết quả duyệt hàng loạt: hồ sơ không duyệt được thì bỏ qua kèm lý do, không làm hỏng cả lô. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class ApproveBatchResultDto {
    int approvedCount;
    List<String> approvedIds;
    List<Skipped> skipped;

    public record Skipped(String evaluationId, String fullName, String reason) {
    }
}
