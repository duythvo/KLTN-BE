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
     * - STAGE_1_INDIVIDUAL (Cá nhân kê khai)
     * - STAGE_2_UNIT_MEETING (Bình xét thi đua)
     * - STAGE_3_SCHOOL_PUBLISH (Hội đồng trường duyệt & công bố)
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

