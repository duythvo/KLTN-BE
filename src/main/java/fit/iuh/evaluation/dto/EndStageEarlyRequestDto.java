package fit.iuh.evaluation.dto;

import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class EndStageEarlyRequestDto {

    /**
     * Giai đoạn cần kết thúc sớm:
     * - STAGE_1_INDIVIDUAL (Cá nhân tự đánh giá)
     * - STAGE_2_PARTY_REVIEW (Chi bộ nhận xét)
     * - STAGE_3_UNIT_MEETING (Đơn vị họp & Tờ trình)
     * - STAGE_4_COUNCIL_APPRAISAL (Hội đồng trường)
     */
    String stage;

    /**
     * Hành động:
     * - END_STAGE (Mặc định: chốt hạn giai đoạn hiện tại và chuyển sang giai đoạn kế tiếp)
     * - REOPEN_STAGE (Mở lại giai đoạn trước để chỉnh sửa hoặc phục vụ test)
     * - FAST_FORWARD (Nhảy trực tiếp đến giai đoạn chỉ định trong targetStage)
     */
    String action;

    /**
     * Giai đoạn đích khi thực hiện FAST_FORWARD hoặc REOPEN
     */
    String targetStage;

    /**
     * Ghi chú lý do kết thúc sớm (ví dụ: "Đã hoàn thành thu thập hồ sơ sớm hơn dự kiến")
     */
    String note;
}

