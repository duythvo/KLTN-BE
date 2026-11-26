-- Thống nhất vai trò hai phân hệ (2026-11-26):
--   • TRUONG_DON_VI gộp vào TRUONG_KHOA (cùng nghĩa thủ trưởng đơn vị);
--   • bỏ vai trò người dùng THU_KY, THU_KY_DON_VI (thư ký họp đã bỏ khi bình xét online;
--     thư ký hội đồng sáng kiến là vai trò thành viên hội đồng council_member.role, không đổi).
INSERT INTO user_roles (user_id, role_name)
SELECT ur.user_id, 'TRUONG_KHOA' FROM user_roles ur
WHERE ur.role_name = 'TRUONG_DON_VI'
  AND EXISTS (SELECT 1 FROM roles r WHERE r.name = 'TRUONG_KHOA')
  AND NOT EXISTS (SELECT 1 FROM user_roles x WHERE x.user_id = ur.user_id AND x.role_name = 'TRUONG_KHOA');

DELETE FROM user_roles WHERE role_name IN ('TRUONG_DON_VI', 'THU_KY', 'THU_KY_DON_VI');
DELETE FROM role_permissions WHERE role_name IN ('TRUONG_DON_VI', 'THU_KY', 'THU_KY_DON_VI');
DELETE FROM roles WHERE name IN ('TRUONG_DON_VI', 'THU_KY', 'THU_KY_DON_VI');
