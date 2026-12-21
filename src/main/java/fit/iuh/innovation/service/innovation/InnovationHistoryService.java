package fit.iuh.innovation.service.innovation;

import java.util.*;

/**
 * Các mốc của hồ sơ theo giai đoạn (mục 13): Nộp → Xếp vào hội đồng → Kết luận Khoa / Trường → Công
 * nhận. Phiếu chấm, yêu cầu chấm lại và chữ ký vẫn lấy ở các API riêng; ở đây chỉ các mốc chuyển
 * giai đoạn.
 */
public interface InnovationHistoryService {

    /** step: draft | khoa | truong | done — khớp các bước ở FE (innovationSteps.ts). */
    record HistoryEvent(
            String step, String label, Date at, String actor, String note, String tone) {}

    /** Các mốc của một sáng kiến theo thời gian (kiểm tra quyền xem). */
    List<HistoryEvent> history(String innovationId);
}
