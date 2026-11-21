-- PHASE-09 (2026-11-20): lịch sử thao tác trên hồ sơ tự đánh giá (ai nộp / nhận xét / duyệt / trả về, lúc nào, lý do).
-- Phục vụ giải quyết khiếu nại: trước đây chỉ giữ lý do trả về gần nhất.
CREATE TABLE IF NOT EXISTS ees_evaluation_action_logs (
    id                 VARCHAR(36) PRIMARY KEY,
    evaluation_id      VARCHAR(36)  NOT NULL REFERENCES ees_personal_evaluations(id) ON DELETE CASCADE,
    action             VARCHAR(30)  NOT NULL, -- SUBMITTED | RESUBMITTED | PARTY_REVIEWED | APPROVED | RETURNED
    actor_personal_id  VARCHAR(100) NOT NULL,
    actor_name         VARCHAR(255),
    note               TEXT,
    created_at         TIMESTAMP    NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_eval_action_log_evaluation ON ees_evaluation_action_logs (evaluation_id, created_at);
