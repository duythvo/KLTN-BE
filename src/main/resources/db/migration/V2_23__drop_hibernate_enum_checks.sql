-- Các bảng ees_* trên database dev từng do Hibernate (ddl-auto: update) tạo, kèm CHECK "<bảng>_<cột>_check" liệt kê
-- giá trị enum TẠI THỜI ĐIỂM TẠO. Thêm giá trị enum mới (UNIT_APPROVED, DOSSIER_APPROVED, REMINDER_REVIEW_DEADLINE...)
-- thì bị CHECK cũ chặn: nút Duyệt hồ sơ lỗi, thông báo "hồ sơ được duyệt" / nhắc hạn duyệt không ghi được.
-- Migration gốc của các bảng này không có CHECK (giá trị enum do Java kiểm soát), nên bỏ các CHECK tự sinh cho thống nhất.
-- Ràng buộc đặt tên chủ đích (ck_*) được giữ nguyên.
DO $$
DECLARE c record;
BEGIN
    FOR c IN
        SELECT con.conname, rel.relname
        FROM pg_constraint con
        JOIN pg_class rel ON rel.oid = con.conrelid
        JOIN pg_namespace nsp ON nsp.oid = rel.relnamespace
        WHERE con.contype = 'c'
          AND nsp.nspname = current_schema()
          AND rel.relname LIKE 'ees\_%'
          AND con.conname LIKE '%\_check'
          AND con.conname NOT LIKE 'ck\_%'
    LOOP
        EXECUTE format('ALTER TABLE %I DROP CONSTRAINT %I', c.relname, c.conname);
    END LOOP;
END $$;
