-- 2026-11-30 PHASE-18 bước B: chỉ còn Mẫu 01 (Mẫu 02 người lao động bỏ từ 2026-11-27) → bỏ ees_personal_evaluations.form_type.
-- Bản điền Mẫu 02 cũ (nếu có) chuyển sang form Mẫu 01 của cùng đợt; hồ sơ đã có bản Mẫu 01 thì giữ bản Mẫu 01.
INSERT INTO ees_period_templates (id, period_id, form_code, created_at)
SELECT gen_random_uuid()::text, f.period_id, 'MAU_01', now()
FROM ees_period_templates f
WHERE f.form_code = 'MAU_02'
  AND EXISTS (SELECT 1 FROM ees_form_submissions s WHERE s.form_id = f.id)
ON CONFLICT (period_id, form_code) DO NOTHING;

UPDATE ees_form_submissions s SET form_id = m1.id
FROM ees_period_templates m2
JOIN ees_period_templates m1 ON m1.period_id = m2.period_id AND m1.form_code = 'MAU_01'
WHERE s.form_id = m2.id AND m2.form_code = 'MAU_02'
  AND NOT EXISTS (SELECT 1 FROM ees_form_submissions x
                  WHERE x.form_id = m1.id AND x.personal_evaluation_id IS NOT DISTINCT FROM s.personal_evaluation_id);

DELETE FROM ees_form_submissions s USING ees_period_templates f
WHERE s.form_id = f.id AND f.form_code = 'MAU_02';

ALTER TABLE ees_personal_evaluations DROP COLUMN IF EXISTS form_type;
