-- 2026-12-14: quyết định công bố (công nhận) sáng kiến. QLKH chọn nhiều sáng kiến Trường đã duyệt, nhập số quyết định,
-- ngày ký và file PDF đã ký thì các sáng kiến đó mới chuyển "Đã công nhận". Bỏ cơ chế tự công bố khi tới giai đoạn Công bố.
CREATE TABLE IF NOT EXISTS recognition_decision (
    id                  VARCHAR(36) PRIMARY KEY,
    innovation_round_id VARCHAR(36) NOT NULL REFERENCES innovation_rounds(id) ON DELETE CASCADE,
    decision_number     VARCHAR(100) NOT NULL,
    issued_date         DATE NOT NULL,
    file_path           VARCHAR(512) NOT NULL,
    file_name           VARCHAR(255) NOT NULL,
    created_by          VARCHAR(100),
    created_at          TIMESTAMP NOT NULL DEFAULT now()
);
-- cùng một số quyết định không được dùng hai lần trong một năm
CREATE UNIQUE INDEX IF NOT EXISTS uq_recognition_decision_number_year
    ON recognition_decision (lower(decision_number), (EXTRACT(YEAR FROM issued_date)));
CREATE INDEX IF NOT EXISTS ix_recognition_decision_round ON recognition_decision (innovation_round_id);

ALTER TABLE innovations ADD COLUMN IF NOT EXISTS recognition_decision_id VARCHAR(36)
    REFERENCES recognition_decision(id) ON DELETE SET NULL;
CREATE INDEX IF NOT EXISTS ix_innovations_recognition_decision ON innovations (recognition_decision_id);
