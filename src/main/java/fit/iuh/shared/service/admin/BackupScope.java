package fit.iuh.shared.service.admin;

import java.util.List;
import java.util.Set;

/**
 * Phạm vi sao lưu / khôi phục: chỉ phân hệ Sáng kiến (cùng dữ liệu dùng chung: tài khoản, đơn vị, thông báo, nhật ký).
 * Dữ liệu và file của phân hệ Đánh giá viên chức không được đưa vào bản sao lưu và không bị khôi phục đè / xoá.
 */
public final class BackupScope {
    private BackupScope() {}

    /** Bảng của phân hệ Đánh giá — bản sao lưu giữ cấu trúc nhưng bỏ dữ liệu (CSDL khôi phục vẫn chạy được). */
    public static final Set<String> EVALUATION_TABLES = Set.of(
            "ees_achievement_history", "ees_ballots", "ees_discipline_records", "ees_dossier_snapshot",
            "ees_emulation_dossiers", "ees_emulation_nominations", "ees_evaluation_action_logs", "ees_evaluation_periods",
            "ees_form_submissions", "ees_monthly_rating_batch_items", "ees_monthly_rating_batches", "ees_monthly_ratings",
            "ees_period_templates", "ees_personal_evaluations", "ees_rule_sets", "ees_school_council_members",
            "ees_school_councils", "ees_unit_evaluations", "ees_vote_candidates", "ees_vote_participations",
            "ees_vote_sessions", "template_sign_requests", "template_sign_steps");

    /** Thư mục file của phân hệ Đánh giá: hồ sơ quét, mẫu biểu Đánh giá, ảnh chữ ký trong hồ sơ. */
    private static final List<String> EVALUATION_PREFIXES = List.of("evaluations/", "templates/evaluation/", "signatures/");

    public static boolean isEvaluationKey(String key) {
        return key != null && EVALUATION_PREFIXES.stream().anyMatch(key::startsWith);
    }
}
