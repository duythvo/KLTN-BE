-- 2026-11-27: thành viên / chủ tịch hội đồng là TẠM THỜI theo từng hội đồng (sáng kiến: council_member.role;
-- hội đồng trường bên đánh giá: ees_school_council_members) — không còn là vai trò tài khoản.
-- Người đang giữ các vai trò này mà không còn vai trò nào khác được giữ lại bằng GIANG_VIEN (vẫn đăng nhập, được chọn vào hội đồng).
INSERT INTO user_roles (user_id, role_name)
SELECT DISTINCT ur.user_id, 'GIANG_VIEN' FROM user_roles ur
WHERE ur.role_name IN ('TV_HOI_DONG', 'TV_HOI_DONG_TRUONG', 'CHU_TICH_HD_TRUONG', 'HOI_DONG_THI_DUA_TRUONG')
  AND EXISTS (SELECT 1 FROM roles r WHERE r.name = 'GIANG_VIEN')
  AND NOT EXISTS (SELECT 1 FROM user_roles x WHERE x.user_id = ur.user_id
                  AND x.role_name NOT IN ('TV_HOI_DONG', 'TV_HOI_DONG_TRUONG', 'CHU_TICH_HD_TRUONG', 'HOI_DONG_THI_DUA_TRUONG'));

DELETE FROM user_roles WHERE role_name IN ('TV_HOI_DONG', 'TV_HOI_DONG_TRUONG', 'CHU_TICH_HD_TRUONG', 'HOI_DONG_THI_DUA_TRUONG');
DELETE FROM role_permissions WHERE role_name IN ('TV_HOI_DONG', 'TV_HOI_DONG_TRUONG', 'CHU_TICH_HD_TRUONG', 'HOI_DONG_THI_DUA_TRUONG');
DELETE FROM roles WHERE name IN ('TV_HOI_DONG', 'TV_HOI_DONG_TRUONG', 'CHU_TICH_HD_TRUONG', 'HOI_DONG_THI_DUA_TRUONG');

-- token cũ còn mang vai trò đã bỏ: buộc đăng nhập lại
UPDATE users SET token_version = token_version + 1;
