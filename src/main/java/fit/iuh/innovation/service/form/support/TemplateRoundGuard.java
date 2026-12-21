package fit.iuh.innovation.service.form.support;

import fit.iuh.innovation.entity.InnovationRound;
import fit.iuh.innovation.entity.enums.InnovationRoundStatus;
import fit.iuh.shared.exception.MarkerTemplateValidationException;

/**
 * Biểu mẫu của đợt chỉ được thêm, sửa, gỡ khi đợt còn Nháp; đợt đang hoạt động giữ nguyên biểu mẫu.
 */
public final class TemplateRoundGuard {
    private TemplateRoundGuard() {}

    /**
     * Mẫu 3 (biên bản họp đơn vị) và Mẫu 4 / Mẫu 5 (danh sách công bố) là văn bản lập trong lúc đợt
     * chạy, không phải hồ sơ người nộp điền: thêm / sửa được ở mọi trạng thái đợt.
     */
    public static void requireEditable(InnovationRound round, String templateType) {
        if ("MAU_3".equals(templateType)
                || "MAU_4".equals(templateType)
                || "MAU_5".equals(templateType)) return;
        requireEditable(round);
    }

    /** Chặn khi đợt không còn Nháp (biểu mẫu thư viện, {@code round == null}, luôn sửa được). */
    public static void requireEditable(InnovationRound round) {
        if (round == null) return; // biểu mẫu thư viện
        var status = round.getInnovationRoundStatus();
        if (status != InnovationRoundStatus.DRAFT) {
            throw new MarkerTemplateValidationException(
                    "Chỉ thêm, sửa hoặc xóa mẫu khi đợt còn ở trạng thái Nháp. Đợt đang hoạt động giữ nguyên mẫu đã kích hoạt.");
        }
    }
}
