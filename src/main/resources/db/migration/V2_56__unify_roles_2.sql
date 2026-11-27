-- Thống nhất vai trò lần 2 (2026-11-27):
--   • TRUONG_KHOA gộp vào QUAN_TRI_VIEN_KHOA; mỗi khoa đúng 1 người giữ (người đang là trưởng đơn vị — departments.head_user_id);
--   • QUAN_TRI_VIEN_HE_THONG gộp vào ADMIN; bỏ USER, CHI_UY_VIEN (và dọn lại TRUONG_DON_VI, THU_KY_DON_VI);
--   • giữ THU_KY (vai trò người dùng của phân hệ sáng kiến);
--   • thêm CHUYEN_VIEN (viên chức không phải giảng viên — trước đây chỉ mang USER); Bí thư kê khai khi được cấp thêm GIANG_VIEN / CHUYEN_VIEN.

-- 1. TRUONG_KHOA → QUAN_TRI_VIEN_KHOA
INSERT INTO user_roles (user_id, role_name)
SELECT DISTINCT ur.user_id, 'QUAN_TRI_VIEN_KHOA' FROM user_roles ur
WHERE ur.role_name IN ('TRUONG_KHOA', 'TRUONG_DON_VI')
  AND EXISTS (SELECT 1 FROM roles r WHERE r.name = 'QUAN_TRI_VIEN_KHOA')
  AND NOT EXISTS (SELECT 1 FROM user_roles x WHERE x.user_id = ur.user_id AND x.role_name = 'QUAN_TRI_VIEN_KHOA');

-- 2. Khoa chưa đặt trưởng đơn vị mà chỉ có đúng 1 người giữ vai trò → người đó là trưởng đơn vị
UPDATE departments d SET head_user_id = (
    SELECT u.user_id FROM users u JOIN user_roles ur ON ur.user_id = u.user_id
    WHERE u.department_id = d.department_id AND ur.role_name = 'QUAN_TRI_VIEN_KHOA')
WHERE d.head_user_id IS NULL
  AND (SELECT count(*) FROM users u JOIN user_roles ur ON ur.user_id = u.user_id
       WHERE u.department_id = d.department_id AND ur.role_name = 'QUAN_TRI_VIEN_KHOA') = 1;

-- 3. Mỗi khoa 1 QTV khoa: chỉ giữ người là trưởng đơn vị của chính khoa mình (tài khoản ADMIN không thuộc khoa cũng bị gỡ — ADMIN đã bao gồm mọi vai trò)
DELETE FROM user_roles ur
WHERE ur.role_name = 'QUAN_TRI_VIEN_KHOA'
  AND NOT EXISTS (SELECT 1 FROM users u JOIN departments d ON d.department_id = u.department_id
                  WHERE u.user_id = ur.user_id AND d.head_user_id = u.user_id);

-- 4. QUAN_TRI_VIEN_HE_THONG → ADMIN
INSERT INTO user_roles (user_id, role_name)
SELECT DISTINCT ur.user_id, 'ADMIN' FROM user_roles ur
WHERE ur.role_name = 'QUAN_TRI_VIEN_HE_THONG'
  AND EXISTS (SELECT 1 FROM roles r WHERE r.name = 'ADMIN')
  AND NOT EXISTS (SELECT 1 FROM user_roles x WHERE x.user_id = ur.user_id AND x.role_name = 'ADMIN');

-- 5. Vai trò mới CHUYEN_VIEN: viên chức không phải giảng viên (kê khai Mẫu 02), chỉ vào phân hệ Đánh giá.
--    Gán cho người thuộc diện kê khai mà sau khi bỏ USER không còn vai trò nào vào được phân hệ Đánh giá để kê khai
--    (vd chỉ có USER, hoặc chỉ USER + QLKH). Không gán cho Bí thư (không kê khai) và người giữ vai trò cấp trường (quy tắc cũ).
INSERT INTO roles (name, description) VALUES ('CHUYEN_VIEN', 'Chuyên viên (viên chức không phải giảng viên)') ON CONFLICT (name) DO NOTHING;
INSERT INTO user_roles (user_id, role_name)
SELECT u.user_id, 'CHUYEN_VIEN' FROM users u
WHERE u.is_evaluation_subject = TRUE
  AND NOT EXISTS (SELECT 1 FROM user_roles x WHERE x.user_id = u.user_id
                  AND x.role_name IN ('GIANG_VIEN', 'CHUYEN_VIEN', 'BI_THU_CHI_BO', 'ADMIN', 'QUAN_TRI_VIEN_HE_THONG',
                                      'ADMIN_TCHC', 'TV_HOI_DONG_TRUONG', 'CHU_TICH_HD_TRUONG'));

-- 6. Xoá vai trò bỏ
DELETE FROM user_roles WHERE role_name IN ('TRUONG_KHOA', 'TRUONG_DON_VI', 'THU_KY_DON_VI', 'QUAN_TRI_VIEN_HE_THONG', 'USER', 'CHI_UY_VIEN');
DELETE FROM role_permissions WHERE role_name IN ('TRUONG_KHOA', 'TRUONG_DON_VI', 'THU_KY_DON_VI', 'QUAN_TRI_VIEN_HE_THONG', 'USER', 'CHI_UY_VIEN');
DELETE FROM roles WHERE name IN ('TRUONG_KHOA', 'TRUONG_DON_VI', 'THU_KY_DON_VI', 'QUAN_TRI_VIEN_HE_THONG', 'USER', 'CHI_UY_VIEN');

-- 7. Ô chữ ký của mẫu trỏ vai trò Trưởng khoa → QTV khoa (chỉ sửa khoá "role" trong "signer")
UPDATE template_version
SET fields_v2_json = regexp_replace(fields_v2_json::text,
        '("signer": \{[^{}]*"role": ")TRUONG_KHOA"', '\1QUAN_TRI_VIEN_KHOA"', 'g')::jsonb
WHERE fields_v2_json::text ~ '"signer": \{[^{}]*"role": "TRUONG_KHOA"';

UPDATE template_sign_steps SET signer_role = 'QUAN_TRI_VIEN_KHOA' WHERE signer_role = 'TRUONG_KHOA';

-- 8. V2_54 đã xoá vai trò THU_KY; nay giữ lại cho phân hệ sáng kiến
INSERT INTO roles (name, description) VALUES ('THU_KY', 'Thư ký (phân hệ Sáng kiến)') ON CONFLICT (name) DO NOTHING;

-- 9. Token cũ còn mang vai trò cũ (TRUONG_KHOA, USER…) → vô hiệu để mọi người đăng nhập lại nhận vai trò mới
UPDATE users SET token_version = token_version + 1;
