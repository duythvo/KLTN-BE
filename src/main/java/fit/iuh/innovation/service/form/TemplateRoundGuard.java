package fit.iuh.innovation.service.form;

import fit.iuh.innovation.entity.InnovationRound;
import fit.iuh.innovation.entity.enums.InnovationRoundStatus;
import fit.iuh.shared.exception.MarkerTemplateValidationException;

/** Round templates may only change while the round is a draft or running (mirrors the template screens). */
public final class TemplateRoundGuard {
    private TemplateRoundGuard() {}

    public static void requireEditable(InnovationRound round) {
        if (round == null) return; // library template
        var status = round.getInnovationRoundStatus();
        if (status != InnovationRoundStatus.DRAFT && status != InnovationRoundStatus.ACTIVE) {
            throw new MarkerTemplateValidationException("Chỉ thêm, sửa hoặc xóa mẫu của đợt Nháp hoặc Đang hoạt động.");
        }
    }
}
