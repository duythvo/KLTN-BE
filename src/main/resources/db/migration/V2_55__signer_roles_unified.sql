-- Ô chữ ký của mẫu còn trỏ vai trò đã bỏ ở V2_54 (TRUONG_DON_VI, THU_KY, THU_KY_DON_VI) thì không tìm được người ký:
-- chuyển sang TRUONG_KHOA (bình xét online: Trưởng khoa làm toàn bộ bước đơn vị). Chỉ sửa khoá "role" trong "signer".
UPDATE template_version
SET fields_v2_json = regexp_replace(fields_v2_json::text,
        '("signer": \{[^{}]*"role": ")(TRUONG_DON_VI|THU_KY_DON_VI|THU_KY)"', '\1TRUONG_KHOA"', 'g')::jsonb
WHERE fields_v2_json::text ~ '"signer": \{[^{}]*"role": "(TRUONG_DON_VI|THU_KY_DON_VI|THU_KY)"';

-- bước ký đã tạo chỉ lưu vai trò để hiển thị
UPDATE template_sign_steps SET signer_role = 'TRUONG_KHOA'
WHERE signer_role IN ('TRUONG_DON_VI', 'THU_KY', 'THU_KY_DON_VI');
