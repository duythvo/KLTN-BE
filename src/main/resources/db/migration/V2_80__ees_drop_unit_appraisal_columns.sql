-- 2026-11-30 PHASE-18: ees_unit_evaluations bỏ kết quả thẩm định cấp Trường kiểu cũ — không còn nơi ghi
-- (API /unit-evaluations/{id}/appraise và SchoolReviewService đã gỡ), nên luôn rỗng.
ALTER TABLE ees_unit_evaluations DROP COLUMN IF EXISTS appraisal_score;
ALTER TABLE ees_unit_evaluations DROP COLUMN IF EXISTS appraisal_rating;
ALTER TABLE ees_unit_evaluations DROP COLUMN IF EXISTS appraisal_comment;
ALTER TABLE ees_unit_evaluations DROP COLUMN IF EXISTS school_criteria_json;
