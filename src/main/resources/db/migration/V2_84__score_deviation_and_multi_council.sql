-- 2026-12-08: nhiều hội đồng mỗi cấp, Hội đồng Trường chấm điểm, phát hiện chấm lệch.

-- Ngưỡng chấm lệch theo bộ quy tắc (QLKH đặt; bản sao theo đợt mang theo)
ALTER TABLE innovation_decision ADD COLUMN IF NOT EXISTS deviation_threshold INTEGER NOT NULL DEFAULT 15;
ALTER TABLE innovation_decision ADD COLUMN IF NOT EXISTS criterion_deviation_pct INTEGER NOT NULL DEFAULT 40;

-- Trạng thái chấm lệch của từng phiếu
ALTER TABLE review_score ADD COLUMN IF NOT EXISTS deviation_status VARCHAR(32) NOT NULL DEFAULT 'NONE';
ALTER TABLE review_score ADD COLUMN IF NOT EXISTS deviation_value DOUBLE PRECISION;
ALTER TABLE review_score ADD COLUMN IF NOT EXISTS deviation_detail JSONB;
ALTER TABLE review_score ADD COLUMN IF NOT EXISTS deviation_reason TEXT;
ALTER TABLE review_score ADD COLUMN IF NOT EXISTS deviation_resolved_by VARCHAR(255);
ALTER TABLE review_score ADD COLUMN IF NOT EXISTS deviation_resolved_at TIMESTAMP;
ALTER TABLE review_score ADD COLUMN IF NOT EXISTS rescore_count INTEGER NOT NULL DEFAULT 0;
CREATE INDEX IF NOT EXISTS idx_review_score_deviation ON review_score (deviation_status) WHERE deviation_status <> 'NONE';
