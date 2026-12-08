-- 2026-12-08: phân hệ Đánh giá viên chức ngừng sử dụng — xoá hẳn dữ liệu biểu mẫu của phân hệ này
-- (mẫu loại "EES:*", phiên bản, mẫu ghim theo đợt, giá trị đã điền, yêu cầu ký, văn bản đã sinh, ảnh chụp hồ sơ).
-- Mẫu Sáng kiến (MAU_1..MAU_5, không có tiền tố EES:) giữ nguyên.
DO $$
DECLARE
    ees_templates TEXT := 'SELECT formt_template_id FROM form_template WHERE upper(coalesce(template_type, '''')) LIKE ''EES:%''';
    ees_versions  TEXT;
BEGIN
    IF to_regclass('form_template') IS NULL THEN RETURN; END IF;
    ees_versions := 'SELECT template_version_id FROM template_version WHERE form_template_id IN (' || ees_templates || ')';

    IF to_regclass('ees_form_submissions') IS NOT NULL THEN EXECUTE 'DELETE FROM ees_form_submissions'; END IF;
    IF to_regclass('ees_period_templates') IS NOT NULL THEN EXECUTE 'DELETE FROM ees_period_templates'; END IF;
    IF to_regclass('ees_dossier_snapshot') IS NOT NULL THEN
        EXECUTE 'DELETE FROM ees_dossier_snapshot WHERE template_id IN (' || ees_templates || ')';
    END IF;
    IF to_regclass('template_sign_steps') IS NOT NULL AND to_regclass('template_sign_requests') IS NOT NULL THEN
        EXECUTE 'DELETE FROM template_sign_steps WHERE sign_request_id IN (SELECT sign_request_id FROM template_sign_requests WHERE form_template_id IN (' || ees_templates || '))';
    END IF;
    IF to_regclass('template_sign_requests') IS NOT NULL THEN
        EXECUTE 'DELETE FROM template_sign_requests WHERE form_template_id IN (' || ees_templates || ')';
    END IF;
    IF to_regclass('generated_documents') IS NOT NULL THEN
        EXECUTE 'DELETE FROM generated_documents WHERE form_template_id IN (' || ees_templates || ') OR template_version_id IN (' || ees_versions || ')';
    END IF;
    EXECUTE 'DELETE FROM template_version WHERE form_template_id IN (' || ees_templates || ')';
    EXECUTE 'DELETE FROM form_template WHERE upper(coalesce(template_type, '''')) LIKE ''EES:%''';
END $$;
