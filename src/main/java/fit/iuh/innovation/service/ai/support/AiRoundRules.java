package fit.iuh.innovation.service.ai.support;

import fit.iuh.innovation.entity.InnovationRound;
import fit.iuh.innovation.entity.enums.PhaseTypeEnum;
import fit.iuh.innovation.service.innovation.support.InnovationSchedule;
import java.time.LocalDate;

/** Quy tắc thời gian của kho đối chiếu AI: đợt nào đã công bố thì bài chưa công nhận rời kho. */
public final class AiRoundRules {
    private AiRoundRules() {}

    /**
     * Ngày đợt công bố: bắt đầu giai đoạn Công bố; không có thì ngày sau hạn cuối đợt (như job
     * runDaily). null: chưa xác định.
     */
    public static LocalDate publishedOn(InnovationRound r) {
        LocalDate announce =
                r.getInnovationPhases() == null
                        ? null
                        : r.getInnovationPhases().stream()
                                .filter(
                                        p ->
                                                p.getPhaseType() == PhaseTypeEnum.ANNOUNCEMENT
                                                        && p.getStartDate() != null)
                                .map(p -> InnovationSchedule.day(p.getStartDate()))
                                .min(LocalDate::compareTo)
                                .orElse(null);
        if (announce != null) return announce;
        return r.getEndDate() == null ? null : InnovationSchedule.day(r.getEndDate()).plusDays(1);
    }

    /**
     * Đợt đã công bố (kết thúc) → sáng kiến chưa công nhận của đợt rời kho đối chiếu ở lần đồng bộ
     * 2:00 của ngày công bố.
     */
    public static boolean expired(InnovationRound r, LocalDate today) {
        LocalDate published = r == null ? null : publishedOn(r);
        return published != null && !today.isBefore(published);
    }
}
