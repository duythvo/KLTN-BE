-- =========================================================================================
-- FLYWAY MIGRATION: V1_4__update_form_type_check_constraint.sql
-- CẬP NHẬT CHECK CONSTRAINT CHO ees_personal_evaluations.form_type
-- HỖ TRỢ CÁC BIỂU MẪU MỚI: MAU_01_VIEN_CHUC, MAU_02_NGUOI_LAO_DONG
-- VÀ TƯƠNG THÍCH NGƯỢC: MAU_02_VIEN_CHUC, MAU_06_NGUOI_LAO_DONG
-- =========================================================================================

-- 1. Xóa Check Constraint cũ do Hibernate ddl-auto hoặc Flyway khởi tạo trước đó
ALTER TABLE ees_personal_evaluations 
DROP CONSTRAINT IF EXISTS ees_personal_evaluations_form_type_check;

-- 2. Thêm Check Constraint mới bao gồm cả giá trị chuẩn mới và alias cũ
ALTER TABLE ees_personal_evaluations 
ADD CONSTRAINT ees_personal_evaluations_form_type_check 
CHECK (form_type IN (
    'MAU_01_VIEN_CHUC', 
    'MAU_02_NGUOI_LAO_DONG', 
    'MAU_02_VIEN_CHUC', 
    'MAU_06_NGUOI_LAO_DONG'
));

