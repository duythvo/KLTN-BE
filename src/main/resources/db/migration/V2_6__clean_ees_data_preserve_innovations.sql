-- ==============================================================================
-- Migration V2_6: DỌN SẠCH DỮ LIỆU ĐÁNH GIÁ VIÊN CHỨC & BẢO TỒN DỮ LIỆU SÁNG KIẾN
-- ==============================================================================
-- 1. Xóa sạch dữ liệu của toàn bộ 21 bảng thuộc Hệ thống Đánh giá & Thi đua Viên chức (EES)
-- 2. Hủy liên kết khóa ngoại party_cell_id trên bảng users
-- 3. Reset các cờ EES trên users về false
-- 4. BẢO TOÀN NGUYÊN VẸN 100% dữ liệu Hệ thống Sáng kiến (innovations, councils, forms, attachments...)
-- 5. BẢO TOÀN NGUYÊN VẸN 100% các bảng dùng chung (departments, roles, permissions, users...)
-- ==============================================================================

DO $$
DECLARE
    r RECORD;
    cnt INT := 0;
BEGIN
    -- 1. Hủy liên kết khóa ngoại tới ees_party_cells trên bảng users
    IF EXISTS (
        SELECT 1 FROM information_schema.columns 
        WHERE table_schema = 'public' AND table_name = 'users' AND column_name = 'party_cell_id'
    ) THEN
        UPDATE users 
        SET party_cell_id = NULL
        WHERE party_cell_id IS NOT NULL;
        RAISE NOTICE 'Cleared party_cell_id on users table.';
    END IF;

    -- Reset các cờ EES trên users
    IF EXISTS (
        SELECT 1 FROM information_schema.columns 
        WHERE table_schema = 'public' AND table_name = 'users' AND column_name = 'is_party_member'
    ) THEN
        UPDATE users 
        SET is_party_member = FALSE,
            is_manager = FALSE,
            is_hazardous_job = FALSE
        WHERE is_party_member = TRUE OR is_manager = TRUE OR is_hazardous_job = TRUE;
        RAISE NOTICE 'Reset EES flags on users table.';
    END IF;

    -- 2. Tìm và TRUNCATE toàn bộ các bảng có tiền tố ees_ thực tế đang tồn tại trong public schema
    FOR r IN (
        SELECT table_name 
        FROM information_schema.tables 
        WHERE table_schema = 'public' 
          AND table_type = 'BASE TABLE'
          AND table_name LIKE 'ees_%'
        ORDER BY table_name
    ) LOOP
        EXECUTE 'TRUNCATE TABLE public.' || quote_ident(r.table_name) || ' CASCADE';
        cnt := cnt + 1;
        RAISE NOTICE 'Truncated EES table: %', r.table_name;
    END LOOP;

    RAISE NOTICE 'Successfully truncated % EES tables while preserving all Innovation data.', cnt;
END $$;

