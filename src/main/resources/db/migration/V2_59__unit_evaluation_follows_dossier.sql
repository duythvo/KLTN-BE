-- Mẫu 07 (ees_unit_evaluations) nằm trong bộ hồ sơ khoa: trạng thái đi cùng hồ sơ thi đua (2026-11-27).
-- Khoa đã ký nộp trước bản sửa này: Mẫu 07 còn DRAFT dù hồ sơ đã nộp / đã được Hội đồng trường chốt.
UPDATE ees_unit_evaluations u
SET status = CASE d.status WHEN 'COUNCIL_APPROVED' THEN 'APPROVED' WHEN 'RETURNED' THEN 'RETURNED' ELSE 'SUBMITTED' END,
    submitted_at = COALESCE(u.submitted_at, d.submitted_at),
    submitted_by = COALESCE(u.submitted_by, d.submitted_by)
FROM ees_emulation_dossiers d
WHERE d.period_id = u.period_id AND d.department_id = u.department_id
  AND d.submitted_at IS NOT NULL
  AND d.status IN ('SUBMITTED', 'PENDING_COUNCIL_EXCEPTION', 'COUNCIL_APPROVED', 'RETURNED')
  AND u.status = 'DRAFT';
