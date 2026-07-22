-- Full system seed data for end-to-end testing.
-- Credentials:
--   admin / admin
--   all other demo accounts / 123456

begin;

truncate table
    reviews,
    review_comment,
    review_score,
    digital_signature,
    report_innovation_detail,
    reports,
    user_signature_profile,
    co_innovation,
    attachments,
    form_data,
    form_field,
    form_template,
    "innovation-phase",
    innovations,
    council_member,
    councils,
    sub_criteria,
    scoring_criteria,
    innovation_rounds,
    innovation_decision,
    user_roles,
    role_permissions,
    users,
    departments,
    roles,
    permissions,
    regulation
restart identity cascade;


insert into roles (name, description) values
('USER', 'Default user'),
('ADMIN', 'System administrator'),
('GIANG_VIEN', 'Giang vien'),
('QUAN_TRI_VIEN_KHOA', 'Quản trị viên khoa'),
('TRUONG_KHOA', 'Trưởng khoa'),
('TV_HOI_DONG', 'Thành viên hội đồng khoa'),
('THU_KY', 'Thư ký hội đồng'),
('QUAN_TRI_VIEN_QLKH_HTQT', 'Quản trị viên phòng QLKH & HTQT'),
('TV_HOI_DONG_TRUONG', 'Thành viên hội đồng trường'),
('CHU_TICH_HD_TRUONG', 'Chủ tịch hội đồng trường'),
('QUAN_TRI_VIEN_HE_THONG', 'Quản trị viên hệ thống');


insert into departments (department_id, department_name, department_code) values
('11111111-1111-1111-1111-111111111111', 'Khoa Công nghệ thông tin', 'CNTT'),
('22222222-2222-2222-2222-222222222222', 'Khoa Quản trị kinh doanh', 'QTKD');

insert into users (user_id, personal_id, full_name, email, phone_number, password, department_id) values
('a1111111-1111-1111-1111-111111111111', 'admin', 'System Admin', 'admin@iuh.edu.vn', '0900000000', '$2a$10$iDvIIaNrmqb7efS3OAal8eqrOGMXUo6ciC7DNqxiJh2HlwMCe.47m', null),
('a2222222-2222-2222-2222-222222222222', 'sys_admin', 'Quản trị viên hệ thống', 'sysadmin@iuh.edu.vn', '0900000001', '$2a$10$15mozfonNVM7.FebIZ1ysOF2neUgHE4G7qrcu58lr9skp0aySE8Ki', null),
('a3333333-3333-3333-3333-333333333333', 'qlkh_admin', 'Quản trị viên QLKH', 'qlkh@iuh.edu.vn', '0900000002', '$2a$10$15mozfonNVM7.FebIZ1ysOF2neUgHE4G7qrcu58lr9skp0aySE8Ki', null),
('b1111111-1111-1111-1111-111111111111', 'dean_cntt', 'Nguyen Van Dean', 'dean.cntt@iuh.edu.vn', '0900000003', '$2a$10$15mozfonNVM7.FebIZ1ysOF2neUgHE4G7qrcu58lr9skp0aySE8Ki', '11111111-1111-1111-1111-111111111111'),
('b2222222-2222-2222-2222-222222222222', 'secretary_cntt', 'Tran Thi Thu Ky', 'thuky.cntt@iuh.edu.vn', '0900000004', '$2a$10$15mozfonNVM7.FebIZ1ysOF2neUgHE4G7qrcu58lr9skp0aySE8Ki', '11111111-1111-1111-1111-111111111111'),
('b3333333-3333-3333-3333-333333333333', 'member_cntt_1', 'Le Van Member 1', 'member1.cntt@iuh.edu.vn', '0900000005', '$2a$10$15mozfonNVM7.FebIZ1ysOF2neUgHE4G7qrcu58lr9skp0aySE8Ki', '11111111-1111-1111-1111-111111111111'),
('b4444444-4444-4444-4444-444444444444', 'member_cntt_2', 'Pham Thi Member 2', 'member2.cntt@iuh.edu.vn', '0900000006', '$2a$10$15mozfonNVM7.FebIZ1ysOF2neUgHE4G7qrcu58lr9skp0aySE8Ki', '11111111-1111-1111-1111-111111111111'),
('c1111111-1111-1111-1111-111111111111', 'chair_truong', 'Le Thi Chu Tich', 'chair@iuh.edu.vn', '0900000007', '$2a$10$15mozfonNVM7.FebIZ1ysOF2neUgHE4G7qrcu58lr9skp0aySE8Ki', null),
('c2222222-2222-2222-2222-222222222222', 'member_truong_1', 'Vo Van Member Truong 1', 'member.truong1@iuh.edu.vn', '0900000008', '$2a$10$15mozfonNVM7.FebIZ1ysOF2neUgHE4G7qrcu58lr9skp0aySE8Ki', null),
('d1111111-1111-1111-1111-111111111111', 'lecturer_1', 'Nguyen Van Lecturer 1', 'gv1@iuh.edu.vn', '0900000009', '$2a$10$15mozfonNVM7.FebIZ1ysOF2neUgHE4G7qrcu58lr9skp0aySE8Ki', '11111111-1111-1111-1111-111111111111'),
('d2222222-2222-2222-2222-222222222222', 'lecturer_2', 'Nguyen Van Lecturer 2', 'gv2@iuh.edu.vn', '0900000010', '$2a$10$15mozfonNVM7.FebIZ1ysOF2neUgHE4G7qrcu58lr9skp0aySE8Ki', '11111111-1111-1111-1111-111111111111'),
('d3333333-3333-3333-3333-333333333333', 'lecturer_3', 'Nguyen Van Lecturer 3', 'gv3@iuh.edu.vn', '0900000011', '$2a$10$15mozfonNVM7.FebIZ1ysOF2neUgHE4G7qrcu58lr9skp0aySE8Ki', '22222222-2222-2222-2222-222222222222');

insert into user_roles (user_id, role_name) values
('a1111111-1111-1111-1111-111111111111', 'ADMIN'),
('a1111111-1111-1111-1111-111111111111', 'QUAN_TRI_VIEN_HE_THONG'),
('a2222222-2222-2222-2222-222222222222', 'QUAN_TRI_VIEN_HE_THONG'),
('a3333333-3333-3333-3333-333333333333', 'QUAN_TRI_VIEN_QLKH_HTQT'),
('b1111111-1111-1111-1111-111111111111', 'TRUONG_KHOA'),
('b1111111-1111-1111-1111-111111111111', 'QUAN_TRI_VIEN_KHOA'),
('b2222222-2222-2222-2222-222222222222', 'THU_KY'),
('b3333333-3333-3333-3333-333333333333', 'TV_HOI_DONG'),
('b4444444-4444-4444-4444-444444444444', 'TV_HOI_DONG'),
('c1111111-1111-1111-1111-111111111111', 'CHU_TICH_HD_TRUONG'),
('c2222222-2222-2222-2222-222222222222', 'TV_HOI_DONG_TRUONG'),
('d1111111-1111-1111-1111-111111111111', 'GIANG_VIEN'),
('d2222222-2222-2222-2222-222222222222', 'GIANG_VIEN'),
('d3333333-3333-3333-3333-333333333333', 'GIANG_VIEN');


commit;
