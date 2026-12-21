package fit.iuh.innovation.entity.enums;

/**
 * Trạng thái vòng đời của FormTemplate.
 *
 * <ul>
 *   <li>DRAFT — đã tải lên, chưa cấu hình xong trường;
 *   <li>ACTIVE — sẵn sàng cho giảng viên dùng;
 *   <li>ARCHIVED — không còn dùng, giữ lại để tra cứu.
 * </ul>
 */
public enum TemplateStatus {
    DRAFT,
    ACTIVE,
    ARCHIVED
}
