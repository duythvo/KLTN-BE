-- ==============================================================================
-- V2_36: DỌN SẠCH DỮ LIỆU CẢ HAI HỆ THỐNG (sáng kiến + đánh giá viên chức) để bắt đầu test lại.
-- GIỮ: người dùng (users, user_roles, roles, permissions, role_permissions, user_signature_profile),
--      khoa (departments), mẫu biểu sáng kiến không gắn đợt (form_template + template_version của chúng),
--      bộ tiêu chí thư viện (innovation_decision.library_template = true + scoring_criteria/sub_criteria của nó),
--      system_backup, flyway_schema_history.
-- XOÁ: mọi bảng ees_*, đợt / sáng kiến / hội đồng / điểm / phiếu / báo cáo / tài liệu sinh ra,
--      mẫu biểu gắn với đợt, bộ tiêu chí bản sao của đợt, nhật ký quản trị.
-- Không dùng TRUNCATE ... CASCADE: users có khoá ngoại tới ees_party_cells, CASCADE sẽ xoá sạch users.
-- File trên MinIO không bị đụng tới (file của bản ghi đã xoá trở thành file mồ côi).
-- ==============================================================================

-- ── Đánh giá viên chức (EES) ──────────────────────────────────────────────────
UPDATE users SET party_cell_id = NULL WHERE party_cell_id IS NOT NULL;

DO $$
DECLARE
    tables TEXT;
BEGIN
    -- mọi bảng ees_* trừ ees_party_cells (users trỏ tới nó) trong MỘT lệnh TRUNCATE, không CASCADE:
    -- nếu còn bảng ngoài danh sách trỏ tới chúng thì lệnh lỗi và cả migration rollback (không mất gì)
    SELECT string_agg(format('public.%I', table_name), ', ' ORDER BY table_name) INTO tables
    FROM information_schema.tables
    WHERE table_schema = 'public' AND table_type = 'BASE TABLE'
      AND table_name LIKE 'ees\_%' AND table_name <> 'ees_party_cells';
    IF tables IS NOT NULL THEN
        EXECUTE 'TRUNCATE TABLE ' || tables || ' RESTART IDENTITY';
    END IF;
END $$;

DELETE FROM ees_party_cells;

-- ── Sáng kiến: con trước, cha sau ─────────────────────────────────────────────
DELETE FROM digital_signature;
DELETE FROM review_comment;
DELETE FROM review_score;
DELETE FROM reviews;
DELETE FROM report_innovation_detail;
DELETE FROM reports;
DELETE FROM council_innovations;
DELETE FROM council_member;
DELETE FROM councils;
DELETE FROM generated_documents;
DELETE FROM form_data;
DELETE FROM attachments;
DELETE FROM co_innovation;
DELETE FROM innovations;

-- mẫu biểu gắn với đợt (bản sao từ thư viện); mẫu không gắn đợt được giữ
DELETE FROM template_field WHERE template_version_id IN (
    SELECT v.template_version_id FROM template_version v JOIN form_template t ON t.formt_template_id = v.form_template_id
    WHERE t.innovation_round_id IS NOT NULL);
DELETE FROM template_version WHERE form_template_id IN (
    SELECT formt_template_id FROM form_template WHERE innovation_round_id IS NOT NULL);
DELETE FROM form_field WHERE form_template_id IN (
    SELECT formt_template_id FROM form_template WHERE innovation_round_id IS NOT NULL);
DELETE FROM form_template WHERE innovation_round_id IS NOT NULL;

DELETE FROM "innovation-phase";
DELETE FROM innovation_rounds;

-- bộ tiêu chí bản sao của các đợt; bộ tiêu chí thư viện được giữ
DELETE FROM sub_criteria WHERE scoring_criteria_id IN (
    SELECT c.scoring_criteria_id FROM scoring_criteria c JOIN innovation_decision d ON d.innovation_decision_id = c.innovation_decision_id
    WHERE NOT COALESCE(d.library_template, FALSE));
DELETE FROM scoring_criteria WHERE innovation_decision_id IN (
    SELECT innovation_decision_id FROM innovation_decision WHERE NOT COALESCE(library_template, FALSE));
DELETE FROM innovation_decision WHERE NOT COALESCE(library_template, FALSE);

DELETE FROM admin_audit_event;
