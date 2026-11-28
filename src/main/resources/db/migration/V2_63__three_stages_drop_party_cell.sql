-- 2026-11-28: bỏ Bí thư chi bộ, chi bộ, nhận xét chi bộ (Mẫu 03); đợt còn 3 giai đoạn:
-- 1 Cá nhân kê khai → 2 Bình xét thi đua → 3 Hội đồng trường duyệt & công bố. Bỏ mốc "hạn duyệt hồ sơ":
-- danh sách bình xét chốt tại hạn nộp hồ sơ cá nhân.

-- ── giai đoạn: đổi mã (active_stage chỉ để hiển thị; tên / mô tả giai đoạn trong phases_json) ──
UPDATE ees_evaluation_periods SET active_stage = CASE active_stage
        WHEN 'STAGE_2_PARTY_REVIEW' THEN 'STAGE_1_INDIVIDUAL'
        WHEN 'STAGE_3_UNIT_MEETING' THEN 'STAGE_2_UNIT_MEETING'
        WHEN 'STAGE_4_COUNCIL_APPRAISAL' THEN 'STAGE_3_SCHOOL_PUBLISH'
        WHEN 'STAGE_5_DECISION_ARCHIVE' THEN 'STAGE_DONE'
        ELSE active_stage END
WHERE active_stage IN ('STAGE_2_PARTY_REVIEW', 'STAGE_3_UNIT_MEETING', 'STAGE_4_COUNCIL_APPRAISAL', 'STAGE_5_DECISION_ARCHIVE');

-- thẻ giai đoạn cũ: bỏ thẻ chi bộ, đổi mã hai thẻ còn lại (dữ liệu thử nghiệm: tên cũ giữ nguyên, sửa lại trên giao diện nếu cần)
UPDATE ees_evaluation_periods
SET phases_json = (
        SELECT CASE WHEN count(*) = 0 THEN NULL ELSE json_agg(
            json_build_object('key', CASE p->>'key'
                                        WHEN 'STAGE_3_UNIT_MEETING' THEN 'STAGE_2_UNIT_MEETING'
                                        WHEN 'STAGE_4_COUNCIL_APPRAISAL' THEN 'STAGE_3_SCHOOL_PUBLISH'
                                        ELSE p->>'key' END,
                              'name', p->>'name', 'description', p->>'description') ORDER BY ord)::text END
        FROM json_array_elements(phases_json::json) WITH ORDINALITY AS t(p, ord)
        WHERE p->>'key' <> 'STAGE_2_PARTY_REVIEW')
WHERE phases_json IS NOT NULL AND phases_json <> '';

ALTER TABLE ees_evaluation_periods DROP COLUMN IF EXISTS review_deadline;

-- ── hồ sơ đã chi bộ nhận xét: về "đã nộp" (AUTO_APPROVE đã đưa vào danh sách thì giữ trạng thái đã duyệt) ──
UPDATE ees_personal_evaluations SET status = CASE WHEN approved_at IS NOT NULL THEN 'UNIT_APPROVED' ELSE 'SUBMITTED' END
WHERE status = 'PARTY_REVIEWED';
DELETE FROM ees_evaluation_action_logs WHERE action = 'PARTY_REVIEWED';
DELETE FROM ees_notifications WHERE type = 'PARTY_REVIEWED';
DELETE FROM ees_supplement_values WHERE owner_type = 'PARTY';
DELETE FROM ees_period_templates WHERE form_code = 'MAU_03';
DELETE FROM ees_dossier_snapshot WHERE archive_key LIKE 'MAU_03:%';

-- ── chi bộ ──
ALTER TABLE users DROP CONSTRAINT IF EXISTS fk_users_party_cell;
ALTER TABLE users DROP COLUMN IF EXISTS party_cell_id;
ALTER TABLE ees_personal_evaluations DROP COLUMN IF EXISTS party_cell_id;
DROP TABLE IF EXISTS ees_party_cell_reviews CASCADE;
DROP TABLE IF EXISTS ees_party_cells CASCADE;

-- ── vai trò Bí thư chi bộ: người chỉ có vai trò này thành Giảng viên (kê khai như mọi giảng viên) ──
INSERT INTO user_roles (user_id, role_name)
SELECT DISTINCT ur.user_id, 'GIANG_VIEN' FROM user_roles ur
WHERE ur.role_name = 'BI_THU_CHI_BO'
  AND EXISTS (SELECT 1 FROM roles r WHERE r.name = 'GIANG_VIEN')
  AND NOT EXISTS (SELECT 1 FROM user_roles x WHERE x.user_id = ur.user_id AND x.role_name <> 'BI_THU_CHI_BO');

DELETE FROM user_roles WHERE role_name = 'BI_THU_CHI_BO';
DELETE FROM role_permissions WHERE role_name = 'BI_THU_CHI_BO';
DELETE FROM roles WHERE name = 'BI_THU_CHI_BO';

-- token cũ còn mang vai trò đã bỏ: buộc đăng nhập lại
UPDATE users SET token_version = token_version + 1;
