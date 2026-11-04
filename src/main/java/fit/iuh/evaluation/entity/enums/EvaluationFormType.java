package fit.iuh.evaluation.entity.enums;

/**
 * Phân loại Biểu mẫu đánh giá chất lượng cá nhân theo danh mục Biểu mẫu IUH (docs/vienchuc/bieumau):
 * - MAU_01_VIEN_CHUC: Mẫu 01 - Phiếu đánh giá, xếp loại chất lượng Viên chức (Giảng viên, Chuyên viên viên chức).
 * - MAU_02_NGUOI_LAO_DONG: Mẫu 02 - Phiếu đánh giá, xếp loại chất lượng Người lao động (Hợp đồng lao động).
 *
 * Giữ các alias cũ (MAU_02_VIEN_CHUC, MAU_06_NGUOI_LAO_DONG) để tương thích ngược dữ liệu.
 */
public enum EvaluationFormType {
    MAU_01_VIEN_CHUC,
    MAU_02_NGUOI_LAO_DONG,

    // Legacy compatibility aliases
    @Deprecated
    MAU_02_VIEN_CHUC,
    @Deprecated
    MAU_06_NGUOI_LAO_DONG
}
