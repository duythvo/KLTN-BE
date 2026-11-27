-- Dọn sạch dữ liệu test (2026-11-27, người dùng xác nhận: mọi tài khoản hiện có đều là tài khoản test).
-- GIỮ: lịch sử Flyway, vai trò & quyền, cấu hình mẫu (form_template, template_version, template_field, form_field),
--       bộ tiêu chí chấm sáng kiến (innovation_decision, scoring_criteria, sub_criteria, regulation),
--       tài khoản 'admin' (chỉ vai trò ADMIN) và khoa / phòng của nó.
-- XOÁ: mọi dữ liệu nghiệp vụ của hai phân hệ (ees_*, đợt / sáng kiến / hội đồng / phiếu chấm…), mọi tài khoản & khoa / phòng còn lại.
-- Bỏ vai trò CHUYEN_VIEN (bỏ Mẫu 02 người lao động — chỉ còn giảng viên kê khai Mẫu 01).
-- Bộ dữ liệu test mới: db/seed/R__Seed_test_data (SEED_TEST_DATA=true).
DO $$
DECLARE
    keep text[] := ARRAY['flyway_schema_history', 'roles', 'permissions', 'role_permissions',
        'users', 'user_roles', 'departments', 'user_signature_profile',
        'form_template', 'template_version', 'template_field', 'form_field',
        'innovation_decision', 'scoring_criteria', 'sub_criteria', 'regulation'];
    admin_id varchar;
    admin_dept varchar;
    pending text[];
    still text[];
    t text;
    pass int := 0;
BEGIN
    SELECT user_id, department_id INTO admin_id, admin_dept FROM users WHERE personal_id = 'admin';
    IF admin_id IS NULL AND EXISTS (SELECT 1 FROM users) THEN
        RAISE EXCEPTION 'Không có tài khoản admin — dừng để không xoá hết tài khoản.';
    END IF;

    -- gỡ liên kết từ bảng giữ lại / bảng dùng chung tới dữ liệu sắp xoá
    UPDATE form_template SET innovation_round_id = NULL WHERE innovation_round_id IS NOT NULL;
    UPDATE users SET party_cell_id = NULL WHERE party_cell_id IS NOT NULL;
    UPDATE departments SET head_user_id = NULL WHERE head_user_id IS NOT NULL;

    -- xoá mọi bảng nghiệp vụ; thứ tự tự dò (bảng còn bị tham chiếu thì để lượt sau)
    SELECT array_agg(table_name::text) INTO pending FROM information_schema.tables
    WHERE table_schema = 'public' AND table_type = 'BASE TABLE' AND table_name <> ALL (keep);
    WHILE coalesce(array_length(pending, 1), 0) > 0 AND pass < 30 LOOP
        still := ARRAY[]::text[];
        FOREACH t IN ARRAY pending LOOP
            BEGIN
                EXECUTE format('DELETE FROM %I', t);
            EXCEPTION WHEN foreign_key_violation THEN
                still := still || t;
            END;
        END LOOP;
        pending := still;
        pass := pass + 1;
    END LOOP;
    IF coalesce(array_length(pending, 1), 0) > 0 THEN
        RAISE EXCEPTION 'Không xoá được các bảng: %', pending;
    END IF;

    -- tài khoản: chỉ giữ admin (một vai trò ADMIN — bao gồm mọi vai trò)
    DELETE FROM user_signature_profile WHERE user_id IS DISTINCT FROM admin_id;
    DELETE FROM user_roles WHERE user_id IS DISTINCT FROM admin_id OR role_name <> 'ADMIN';
    DELETE FROM users WHERE user_id IS DISTINCT FROM admin_id;
    DELETE FROM departments WHERE department_id IS DISTINCT FROM admin_dept;

    -- bỏ vai trò Chuyên viên
    DELETE FROM role_permissions WHERE role_name = 'CHUYEN_VIEN';
    DELETE FROM roles WHERE name = 'CHUYEN_VIEN';
END $$;
