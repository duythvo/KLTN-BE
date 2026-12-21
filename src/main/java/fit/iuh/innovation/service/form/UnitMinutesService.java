package fit.iuh.innovation.service.form;

import fit.iuh.innovation.entity.GeneratedDocument;
import java.util.*;

/**
 * Mẫu 3 — biên bản họp đơn vị đánh giá sáng kiến. Khoa (Quản trị viên khoa) lập cho sáng kiến của
 * khoa mình, Phòng QLKH lập / xem cho mọi khoa. File lập xong được lưu lại để mở lại, xem PDF hoặc
 * tải về.
 */
public interface UnitMinutesService {
    String TYPE = "MAU_3";

    /** Một biên bản Mẫu 3 đã lập. */
    record View(
            String id,
            String templateId,
            String roundId,
            String roundName,
            String departmentName,
            int innovationCount,
            String generatedBy,
            Date createdAt,
            String fileName) {}

    /** Mẫu 3 của đợt (chưa có thì lấy từ thư viện vào đợt). */
    String template(String roundId);

    /** Các biên bản Mẫu 3 người đang đăng nhập được xem (lọc theo đợt nếu có). */
    List<View> list(String roundId);

    /**
     * Quyền đọc file Mẫu 3: người lập, Phòng QLKH / Admin, hoặc Quản trị viên khoa cùng khoa với
     * biên bản.
     */
    boolean canRead(GeneratedDocument doc);
}
