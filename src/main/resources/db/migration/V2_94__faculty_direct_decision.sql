-- 2026-12-15: sáng kiến không chấm điểm — Khoa duyệt thẳng (không qua hội đồng), rồi ký Mẫu 2 và QLKH công bố.
ALTER TABLE innovations ADD COLUMN IF NOT EXISTS khoa_decided_at TIMESTAMP(6) NULL;
ALTER TABLE innovations ADD COLUMN IF NOT EXISTS khoa_decided_by VARCHAR(255) NULL;
