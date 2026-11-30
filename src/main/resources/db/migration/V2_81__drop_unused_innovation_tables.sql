-- 2026-11-30 Gộp nhánh main (refactor song song): bỏ bảng / cột không còn code dùng phía Sáng kiến & dùng chung.
-- Nội dung lấy từ V2_65/V2_66 của main (đổi số để không trùng lịch sử Flyway của phase17); các bảng đều trống.
DROP TABLE IF EXISTS form_data CASCADE;
DROP TABLE IF EXISTS form_field CASCADE;
DROP TABLE IF EXISTS template_field CASCADE;
DROP TABLE IF EXISTS digital_signature CASCADE;
DROP TABLE IF EXISTS user_signature_profile CASCADE;
DROP TABLE IF EXISTS report_innovation_detail CASCADE;
DROP TABLE IF EXISTS reports CASCADE;
DROP TABLE IF EXISTS review_comment CASCADE;
DROP TABLE IF EXISTS regulation CASCADE;

ALTER TABLE template_version DROP COLUMN IF EXISTS migration_report_json;
ALTER TABLE attachments DROP COLUMN IF EXISTS created_by, DROP COLUMN IF EXISTS update_by;
ALTER TABLE generated_documents DROP COLUMN IF EXISTS original_template_name, DROP COLUMN IF EXISTS file_size;
