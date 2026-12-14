-- 2026-12-14: gỡ hẳn phân hệ Đánh giá & Thi đua viên chức (EES); hệ thống chỉ còn phân hệ Sáng kiến.
-- Xoá dữ liệu + bảng của EES, các cột EES trên users, vai trò TC-HC / hội đồng thi đua trường, biểu mẫu loại "EES:…",
-- thông báo của EES; bảng thông báo dùng chung đổi tên ees_notifications → notifications.
-- KHÔNG đảo ngược được: sao lưu CSDL trước khi chạy.

-- 1. Bảng của EES (mọi bảng ees_* trừ bảng thông báo dùng chung) và luồng ký biểu mẫu EES
DO $$
DECLARE t RECORD;
BEGIN
    FOR t IN SELECT tablename FROM pg_tables
             WHERE schemaname = current_schema() AND tablename LIKE 'ees\_%' AND tablename <> 'ees_notifications'
    LOOP
        EXECUTE format('DROP TABLE IF EXISTS %I CASCADE', t.tablename);
    END LOOP;
END $$;
DROP TABLE IF EXISTS template_sign_steps CASCADE;
DROP TABLE IF EXISTS template_sign_requests CASCADE;

-- 2. Biểu mẫu của EES (loại "EES:…") cùng phiên bản và văn bản đã sinh
DELETE FROM generated_documents
WHERE form_template_id IN (SELECT formt_template_id FROM form_template WHERE upper(template_type) LIKE 'EES:%')
   OR template_version_id IN (SELECT v.template_version_id FROM template_version v
                              JOIN form_template t ON t.formt_template_id = v.form_template_id WHERE upper(t.template_type) LIKE 'EES:%');
DELETE FROM template_version
WHERE form_template_id IN (SELECT formt_template_id FROM form_template WHERE upper(template_type) LIKE 'EES:%');
DELETE FROM form_template WHERE upper(template_type) LIKE 'EES:%';

-- 3. Thông báo: chỉ giữ loại của phân hệ Sáng kiến, đổi tên bảng
DELETE FROM ees_notifications
WHERE type NOT IN ('RESCORE_REQUESTED', 'SCORE_DEVIATION_FLAGGED', 'SCORING_DEADLINE_SOON', 'DUPLICATE_SUSPECTED',
                   'INNOVATION_REASSIGNED', 'INNOVATION_RECOGNIZED');
ALTER TABLE IF EXISTS ees_notifications DROP CONSTRAINT IF EXISTS ees_notifications_type_check;
ALTER TABLE IF EXISTS ees_notifications RENAME TO notifications;
ALTER INDEX IF EXISTS ees_notifications_pkey RENAME TO notifications_pkey;

-- 4. Cột EES trên users
ALTER TABLE users DROP COLUMN IF EXISTS is_manager;
ALTER TABLE users DROP COLUMN IF EXISTS is_party_member;
ALTER TABLE users DROP COLUMN IF EXISTS is_hazardous_job;
ALTER TABLE users DROP COLUMN IF EXISTS hire_date;
ALTER TABLE users DROP COLUMN IF EXISTS is_evaluation_subject;

-- 5. Vai trò chỉ dùng cho EES
DELETE FROM user_roles WHERE role_name IN ('ADMIN_TCHC', 'TV_HOI_DONG_TRUONG', 'CHU_TICH_HD_TRUONG', 'HOI_DONG_THI_DUA_TRUONG');
DELETE FROM role_permissions WHERE role_name IN ('ADMIN_TCHC', 'TV_HOI_DONG_TRUONG', 'CHU_TICH_HD_TRUONG', 'HOI_DONG_THI_DUA_TRUONG');
DELETE FROM roles WHERE name IN ('ADMIN_TCHC', 'TV_HOI_DONG_TRUONG', 'CHU_TICH_HD_TRUONG', 'HOI_DONG_THI_DUA_TRUONG');
