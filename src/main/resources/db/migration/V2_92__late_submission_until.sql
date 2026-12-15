-- 2026-12-15: nộp trễ có ngày "Nộp trễ đến"; hạn chót ràng buộc và nộp trễ được chọn cùng lúc.
ALTER TABLE "innovation-phase" ADD COLUMN IF NOT EXISTS late_submission_until TIMESTAMP(6) NULL;
ALTER TABLE innovations ADD COLUMN IF NOT EXISTS late_submitted BOOLEAN NOT NULL DEFAULT FALSE;
