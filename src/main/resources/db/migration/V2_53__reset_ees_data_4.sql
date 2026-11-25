-- ==============================================================================
-- V2_53: RESET DỮ LIỆU ĐÁNH GIÁ THI ĐUA (EES) — lần 4 (2026-11-25, sau bình xét online + mẫu đơn vị sinh theo mẫu), cùng phạm vi V2_51. Xoá cả mẫu ghim theo đợt (ees_period_templates) và giá trị mẫu bổ sung (ees_supplement_values) vì gắn với đợt; cấu hình biểu mẫu (form_template, template_version, file gắn trên MinIO) giữ nguyên.
-- XOÁ: mọi bảng ees_* (đợt, điểm tháng, kỷ luật, hồ sơ kê khai, nhận xét chi bộ, phiên bỏ phiếu, Mẫu 07,
--      hồ sơ đơn vị, quyết định, lịch sử thi đua, thông báo).
-- GIỮ: tài khoản, vai trò, khoa, chữ ký Profile, chi bộ + Đảng viên đã gán (ees_party_cells, users.party_cell_id),
--      dữ liệu sáng kiến, cấu hình biểu mẫu (form_template / template_version / template_field, file gắn mẫu trên MinIO),
--      văn bản ký (template_sign_*).
-- Tài khoản không phải tài khoản test (email @test.iuh.edu.vn) trong các khoa test (CNTT, QTKD, KTQR) — vd. gv_cntt_01…20,
-- gv_normal, gv_dangvien do nút dev cũ tạo — không còn là đối tượng đánh giá (không xoá; bật lại: is_evaluation_subject = true).
-- Không CASCADE: nếu còn bảng ngoài danh sách trỏ khoá ngoại tới các bảng này thì lỗi và rollback cả migration (không mất gì).
-- File trên MinIO không bị đụng tới.
-- ==============================================================================

DO $$
DECLARE
    tables TEXT;
BEGIN
    SELECT string_agg(format('public.%I', table_name), ', ' ORDER BY table_name) INTO tables
    FROM information_schema.tables
    WHERE table_schema = 'public' AND table_type = 'BASE TABLE'
      AND table_name LIKE 'ees\_%' AND table_name <> 'ees_party_cells';
    IF tables IS NOT NULL THEN
        EXECUTE 'TRUNCATE TABLE ' || tables || ' RESTART IDENTITY';
    END IF;
END $$;

UPDATE users SET is_evaluation_subject = FALSE
WHERE COALESCE(email, '') NOT LIKE '%@test.iuh.edu.vn'
  AND department_id IN (SELECT department_id FROM departments WHERE department_code IN ('CNTT', 'QTKD', 'KTQR'));
