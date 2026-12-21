package fit.iuh.innovation.service.innovation;

/**
 * Việc hằng ngày của đợt: chốt biểu quyết / chấm cấp Trường khi tới giai đoạn Công bố, và chuyển
 * đợt đã qua ngày kết thúc sang Hoàn tất. Idempotent: chạy lại (vd. lúc khởi động) không gây hại.
 */
public interface InnovationRoundLifecycleService {
    void runDaily();
}
