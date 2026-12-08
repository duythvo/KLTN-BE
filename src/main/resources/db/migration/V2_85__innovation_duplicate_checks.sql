-- 2026-12-08 (Phase 19): kết quả AI kiểm tra trùng sáng kiến — 1 dòng / sáng kiến (lần kiểm tra mới nhất).
CREATE TABLE IF NOT EXISTS innovation_duplicate_checks (
    innovation_id VARCHAR(36) PRIMARY KEY REFERENCES innovations(id) ON DELETE CASCADE,
    status        VARCHAR(16) NOT NULL,          -- PENDING | DONE | FAILED | LIMITED
    level         VARCHAR(16),                   -- NONE | SAME_TOPIC | SUSPECTED | DUPLICATE
    result_json   JSONB,
    error         TEXT,
    check_day     DATE,                          -- ngày của check_count (giới hạn lần kiểm tra / ngày)
    check_count   INTEGER NOT NULL DEFAULT 0,
    checked_at    TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_innovation_duplicate_checks_level ON innovation_duplicate_checks (level);
