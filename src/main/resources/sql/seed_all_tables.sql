-- ==============================================================================
-- TOÀN BỘ SEED DATA HỆ THỐNG IUH-EES (43 BẢNG CƠ SỞ DỮ LIỆU)
-- PHỤC VỤ INTEGRATION TEST & UI MANUAL TEST (THEO MANUAL-TEST-CASES-UI.MD)
-- ==============================================================================

BEGIN;

-- ==============================================================================
-- 0. XÓA SẠCH TOÀN BỘ DỮ LIỆU CŨ (TRUNCATE ALL 46 TABLES CASCADE, GIỮ FLYWAY)
-- ==============================================================================
TRUNCATE TABLE
    attachments,
    co_innovation,
    council_innovations,
    council_member,
    councils,
    departments,
    digital_signature,
    ees_audit_logs,
    ees_council_reviews,
    ees_discipline_records,
    ees_emulation_decisions,
    ees_emulation_dossiers,
    ees_emulation_nominations,
    ees_evaluation_periods,
    ees_monthly_ratings,
    ees_paper_ballot_results,
    ees_party_cell_reviews,
    ees_party_cells,
    ees_personal_cvs,
    ees_personal_evaluations,
    ees_rule_sets,
    ees_unit_evaluations,
    form_data,
    form_field,
    form_template,
    generated_documents,
    "innovation-phase",
    innovation_decision,
    innovation_rounds,
    innovations,
    permissions,
    regulation,
    report_innovation_detail,
    reports,
    review_comment,
    review_score,
    reviews,
    role_permissions,
    roles,
    scoring_criteria,
    sub_criteria,
    template_field,
    template_version,
    user_roles,
    user_signature_profile,
    users
RESTART IDENTITY CASCADE;

-- ------------------------------------------------------------------------------
-- 1. BẢNG ROLES (Insert Sequence: 1)
-- ------------------------------------------------------------------------------
INSERT INTO roles (name, description) VALUES
('ADMIN', 'Quản trị viên toàn quyền hệ thống'),
('QUAN_TRI_VIEN_HE_THONG', 'Quản trị viên hạ tầng kỹ thuật hệ thống'),
('ADMIN_TCHC', 'Quản trị viên Thường trực TĐ-KT Phòng Tổ chức - Hành chính'),
('USER', 'Người dùng tiêu chuẩn / Cán bộ viên chức'),
('GIANG_VIEN', 'Giảng viên giảng dạy và nghiên cứu khoa học'),
('QUAN_TRI_VIEN_KHOA', 'Quản trị viên phụ trách cấp Khoa / Viện'),
('TRUONG_KHOA', 'Trưởng khoa / Trưởng đơn vị đào tạo'),
('TRUONG_DON_VI', 'Thủ trưởng đơn vị cơ sở'),
('TV_HOI_DONG', 'Thành viên Hội đồng thi đua khen thưởng cấp cơ sở/Khoa'),
('THU_KY', 'Thư ký Hội đồng thi đua khen thưởng'),
('QUAN_TRI_VIEN_QLKH_HTQT', 'Quản trị viên Phòng Quản lý Khoa học & Hợp tác Quốc tế'),
('TV_HOI_DONG_TRUONG', 'Thành viên Hội đồng Thi đua - Khen thưởng cấp Trường'),
('CHU_TICH_HD_TRUONG', 'Chủ tịch Hội đồng Thi đua - Khen thưởng cấp Trường (Hiệu trưởng)')
ON CONFLICT (name) DO UPDATE SET description = EXCLUDED.description;

-- ------------------------------------------------------------------------------
-- 2. BẢNG PERMISSIONS (Insert Sequence: 2)
-- ------------------------------------------------------------------------------
INSERT INTO permissions (name, description) VALUES
('USER_VIEW', 'Quyền tra cứu thông tin người dùng'),
('USER_MANAGE', 'Quyền thêm, sửa, xóa, khóa tài khoản người dùng'),
('PERIOD_VIEW', 'Quyền xem danh sách các đợt đánh giá thi đua'),
('PERIOD_MANAGE', 'Quyền tạo mới, cấu hình hạn chót và đóng đợt đánh giá'),
('RATINGS_IMPORT', 'Quyền upload và import ma trận xếp loại 12 tháng qua Excel'),
('EVAL_SELF_SUBMIT', 'Quyền điền và nộp Phiếu tự đánh giá Mẫu 01/02 cá nhân'),
('EVAL_UNIT_APPRAISE', 'Quyền chấm điểm đơn vị Mẫu 07 và lập Tờ trình 01, Biên bản 02'),
('EVAL_COUNCIL_REVIEW', 'Quyền thẩm định cấp Trường và phát hiện vượt trần 15%'),
('DECISION_PUBLISH', 'Quyền ban hành Quyết định khen thưởng và công bố toàn trường'),
('AUDIT_LOG_VIEW', 'Quyền tra cứu nhật ký kiểm toán hệ thống bất biến'),
('INNOVATION_SUBMIT', 'Quyền nộp hồ sơ sáng kiến cải tiến cấp cơ sở'),
('INNOVATION_EVALUATE', 'Quyền chấm điểm phiếu đánh giá sáng kiến trong hội đồng')
ON CONFLICT (name) DO UPDATE SET description = EXCLUDED.description;

-- ------------------------------------------------------------------------------
-- 3. BẢNG ROLE_PERMISSIONS (Insert Sequence: 3)
-- ------------------------------------------------------------------------------
INSERT INTO role_permissions (role_name, permission_name) VALUES
('ADMIN', 'USER_VIEW'), ('ADMIN', 'USER_MANAGE'), ('ADMIN', 'PERIOD_VIEW'), ('ADMIN', 'PERIOD_MANAGE'),
('ADMIN', 'RATINGS_IMPORT'), ('ADMIN', 'EVAL_COUNCIL_REVIEW'), ('ADMIN', 'DECISION_PUBLISH'), ('ADMIN', 'AUDIT_LOG_VIEW'),
('ADMIN_TCHC', 'PERIOD_VIEW'), ('ADMIN_TCHC', 'PERIOD_MANAGE'), ('ADMIN_TCHC', 'RATINGS_IMPORT'), 
('ADMIN_TCHC', 'EVAL_COUNCIL_REVIEW'), ('ADMIN_TCHC', 'DECISION_PUBLISH'), ('ADMIN_TCHC', 'AUDIT_LOG_VIEW'),
('TRUONG_KHOA', 'USER_VIEW'), ('TRUONG_KHOA', 'EVAL_SELF_SUBMIT'), ('TRUONG_KHOA', 'EVAL_UNIT_APPRAISE'),
('TRUONG_DON_VI', 'USER_VIEW'), ('TRUONG_DON_VI', 'EVAL_SELF_SUBMIT'), ('TRUONG_DON_VI', 'EVAL_UNIT_APPRAISE'),
('THU_KY', 'USER_VIEW'), ('THU_KY', 'EVAL_SELF_SUBMIT'), ('THU_KY', 'EVAL_UNIT_APPRAISE'),
('GIANG_VIEN', 'USER_VIEW'), ('GIANG_VIEN', 'EVAL_SELF_SUBMIT'), ('GIANG_VIEN', 'INNOVATION_SUBMIT'),
('USER', 'USER_VIEW'), ('USER', 'EVAL_SELF_SUBMIT'),
('TV_HOI_DONG_TRUONG', 'EVAL_COUNCIL_REVIEW'), ('TV_HOI_DONG_TRUONG', 'INNOVATION_EVALUATE'),
('CHU_TICH_HD_TRUONG', 'EVAL_COUNCIL_REVIEW'), ('CHU_TICH_HD_TRUONG', 'DECISION_PUBLISH')
ON CONFLICT (role_name, permission_name) DO NOTHING;

-- ------------------------------------------------------------------------------
-- 4. BẢNG DEPARTMENTS (Insert Sequence: 4)
-- ------------------------------------------------------------------------------
INSERT INTO departments (department_id, department_code, department_name) VALUES
('5ae02ed8-5bec-49eb-934f-5a13f7c7eeba', 'CNTT', 'Khoa Công nghệ thông tin'),
('bcfc1165-2f07-4a44-8e10-415e0ee604ef', 'DDT', 'Khoa Điện - Điện tử'),
('53f27a95-9b92-4e29-8cb8-188890944936', 'CK', 'Khoa Cơ khí'),
('07d76785-ced2-44f0-97f1-6d837d40954e', 'QTKD', 'Khoa Quản trị kinh doanh'),
('b1168424-80e8-4d3f-a5d2-d80346234f13', 'TCNH', 'Khoa Tài chính - Ngân hàng'),
('f4b24510-d39a-4c01-8e96-c10ef029a5e1', 'NN', 'Khoa Ngoại ngữ'),
('d1691b7b-1234-4844-872b-7ecea9072f0e', 'HOA', 'Khoa Công nghệ Hóa học'),
('8c99370d-2fa7-4272-a802-9a28757e3611', 'PDT', 'Phòng Đào tạo'),
('99999999-9999-9999-9999-999999999991', 'TCHC', 'Phòng Tổ chức - Hành chính'),
('99999999-9999-9999-9999-999999999992', 'BGH', 'Ban Giám hiệu')
ON CONFLICT (department_id) DO UPDATE SET 
    department_name = EXCLUDED.department_name,
    department_code = EXCLUDED.department_code;

-- ------------------------------------------------------------------------------
-- 5. BẢNG EES_PARTY_CELLS (Insert Sequence: 5)
-- ------------------------------------------------------------------------------
INSERT INTO ees_party_cells (id, code, name, description) VALUES
('pc-cntt-001', 'CB-CNTT', 'Chi bộ 1 - Khoa Công nghệ thông tin', 'Chi bộ cơ sở thuộc Đảng bộ Trường ĐHCN TP.HCM phụ trách Khoa CNTT'),
('pc-tchc-002', 'CB-TCHC', 'Chi bộ 2 - Khối Phòng ban Quản lý', 'Chi bộ cơ sở phụ trách Phòng TC-HC, Phòng Đào tạo và các phòng chức năng'),
('pc-qtkd-003', 'CB-QTKD', 'Chi bộ 3 - Khoa Quản trị kinh doanh', 'Chi bộ cơ sở phụ trách Khoa Quản trị kinh doanh')
ON CONFLICT (id) DO UPDATE SET name = EXCLUDED.name, code = EXCLUDED.code, description = EXCLUDED.description;

-- ------------------------------------------------------------------------------
-- 6. BẢNG USERS (Insert Sequence: 6)
-- Password hashes:
-- 'admin': $2a$10$r2jmLj5s0u.MsEKNPVcWzeKIZJXaU0yRrNDULy8xwgcZvdiykfWa2
-- 'password123': $2a$10$FgQTAx8LXs76zqMIexWqi.cfmzb10mkkOodUOKZ4ydPAZTARoamAm
-- ------------------------------------------------------------------------------
INSERT INTO users (user_id, personal_id, full_name, email, phone_number, password, department_id, is_manager, is_party_member, is_hazardous_job, party_cell_id) VALUES
-- Admin / Superadmin
('07a8d074-e7cd-4e12-bb7a-05f78f196401', 'admin', 'Quản Trị Viên Hệ Thống (Phòng TC-HC)', 'admin@iuh.edu.vn', '0901000001', '$2a$10$r2jmLj5s0u.MsEKNPVcWzeKIZJXaU0yRrNDULy8xwgcZvdiykfWa2', '99999999-9999-9999-9999-999999999991', true, true, false, 'pc-tchc-002'),
('4842a004-574f-4db9-baf9-c86099147f69', 'superadmin', 'Quản Trị Viên Toàn Quyền IUH-EES', 'superadmin@iuh.edu.vn', '0901000002', '$2a$10$FgQTAx8LXs76zqMIexWqi.cfmzb10mkkOodUOKZ4ydPAZTARoamAm', '99999999-9999-9999-9999-999999999991', true, true, false, 'pc-tchc-002'),

-- Lãnh đạo Khoa CNTT
('18545166-b3a5-4ec3-98e4-5858d4127772', 'qtv_khoa', 'TS. Lê Quản Trị Khoa', 'qtv_khoa@iuh.edu.vn', '0901002001', '$2a$10$FgQTAx8LXs76zqMIexWqi.cfmzb10mkkOodUOKZ4ydPAZTARoamAm', '5ae02ed8-5bec-49eb-934f-5a13f7c7eeba', true, true, false, 'pc-cntt-001'),
('10930fa1-fc3c-48b3-a7de-38638c181f5b', '01002001', 'TS. Lê Quản Trị Khoa (Mã nhân sự)', 'qtv_khoa.seed@iuh.edu.vn', '0901002002', '$2a$10$FgQTAx8LXs76zqMIexWqi.cfmzb10mkkOodUOKZ4ydPAZTARoamAm', '5ae02ed8-5bec-49eb-934f-5a13f7c7eeba', true, true, false, 'pc-cntt-001'),

-- Giảng viên chuẩn kiểm thử (Happy path & Eligibility)
('1a3592eb-8fbb-40fd-948f-f6e8e3b542f6', 'giangvien', 'TS. Nguyễn Văn Giảng', 'giangvien@iuh.edu.vn', '0901003001', '$2a$10$FgQTAx8LXs76zqMIexWqi.cfmzb10mkkOodUOKZ4ydPAZTARoamAm', '5ae02ed8-5bec-49eb-934f-5a13f7c7eeba', false, false, false, 'pc-cntt-001'),
('b5df06ef-c457-4549-b087-4acba7529f61', '01003001', 'TS. Nguyễn Văn Giảng (Mã nhân sự)', 'giangvien.seed@iuh.edu.vn', '0901003003', '$2a$10$FgQTAx8LXs76zqMIexWqi.cfmzb10mkkOodUOKZ4ydPAZTARoamAm', '5ae02ed8-5bec-49eb-934f-5a13f7c7eeba', false, false, false, 'pc-cntt-001'),

-- Giảng viên 2: Đủ LĐTT, Không đủ CSTĐCS do thiếu sáng kiến
('3d68398f-867a-4427-a679-1f44616425bb', '01003002', 'ThS. Trần Thị Giảng 2', 'giangvien2@iuh.edu.vn', '0901003002', '$2a$10$FgQTAx8LXs76zqMIexWqi.cfmzb10mkkOodUOKZ4ydPAZTARoamAm', '5ae02ed8-5bec-49eb-934f-5a13f7c7eeba', false, false, false, 'pc-cntt-001'),

-- Giảng viên 3: Rớt LĐTT do có tháng C và Kỷ luật Cảnh cáo
('164112cd-4809-4f52-ad59-d6ef1bdedcde', '01003003', 'ThS. Hoàng Văn Rớt (Kỷ luật & Rớt LĐTT)', 'giangvien3@iuh.edu.vn', '0901003004', '$2a$10$FgQTAx8LXs76zqMIexWqi.cfmzb10mkkOodUOKZ4ydPAZTARoamAm', '5ae02ed8-5bec-49eb-934f-5a13f7c7eeba', false, false, false, 'pc-cntt-001'),

-- Chuyên viên hành chính (Mẫu 02 Người lao động)
('f3fa0e3f-326d-49e9-9f22-540af1e7ef35', '02001001', 'CN. Phạm Hành Chính', 'chuyenvien@iuh.edu.vn', '0902001001', '$2a$10$FgQTAx8LXs76zqMIexWqi.cfmzb10mkkOodUOKZ4ydPAZTARoamAm', '8c99370d-2fa7-4272-a802-9a28757e3611', false, false, false, 'pc-tchc-002'),

-- Thành viên Hội đồng Trường
('436ee4d2-1972-46ce-9b69-8a39caae69be', 'tv_hoidong', 'PGS.TS. Trần Thị Hội Đồng', 'tv_hoidong@iuh.edu.vn', '0901004001', '$2a$10$FgQTAx8LXs76zqMIexWqi.cfmzb10mkkOodUOKZ4ydPAZTARoamAm', '5ae02ed8-5bec-49eb-934f-5a13f7c7eeba', false, true, false, 'pc-cntt-001'),
('ea9bf567-f2e2-45a2-b80a-9a9220de3b04', '01004001', 'PGS.TS. Trần Thị Hội Đồng (Mã nhân sự)', 'tv_hoidong.seed@iuh.edu.vn', '0901004002', '$2a$10$FgQTAx8LXs76zqMIexWqi.cfmzb10mkkOodUOKZ4ydPAZTARoamAm', '5ae02ed8-5bec-49eb-934f-5a13f7c7eeba', false, true, false, 'pc-cntt-001'),

-- Quản trị viên Phòng QLKH
('51f28577-a7a3-451d-8a60-fdd31e964980', 'qtv_qlkh', 'ThS. Phạm Khoa Học (QLKH & HTQT)', 'qtv_qlkh@iuh.edu.vn', '0903001001', '$2a$10$FgQTAx8LXs76zqMIexWqi.cfmzb10mkkOodUOKZ4ydPAZTARoamAm', '99999999-9999-9999-9999-999999999991', false, true, false, 'pc-tchc-002'),

-- Thư ký Hội đồng cơ sở
('b2222222-2222-2222-2222-222222222222', 'secretary_cntt', 'ThS. Trần Thị Thư Ký', 'thuky.cntt@iuh.edu.vn', '0901002003', '$2a$10$FgQTAx8LXs76zqMIexWqi.cfmzb10mkkOodUOKZ4ydPAZTARoamAm', '5ae02ed8-5bec-49eb-934f-5a13f7c7eeba', false, true, false, 'pc-cntt-001'),

-- Chủ tịch Hội đồng Trường (Hiệu trưởng)
('c1111111-1111-1111-1111-111111111111', 'chair_truong', 'GS.TS. Lê Thị Chủ Tịch (Hiệu trưởng)', 'chair@iuh.edu.vn', '0900000007', '$2a$10$FgQTAx8LXs76zqMIexWqi.cfmzb10mkkOodUOKZ4ydPAZTARoamAm', '99999999-9999-9999-9999-999999999992', true, true, false, 'pc-tchc-002'),

-- Tài khoản kiểm thử biên độ: XSS & Ký tự đặc biệt
('e1111111-1111-1111-1111-111111111111', 'user_xss_boundary', '<b>TS. Lương Biên Độ</b> <script>alert(''XSS'')</script> & Đặc Biệt "2026" 🌟', 'xss.test@iuh.edu.vn', '0909999001', '$2a$10$FgQTAx8LXs76zqMIexWqi.cfmzb10mkkOodUOKZ4ydPAZTARoamAm', '5ae02ed8-5bec-49eb-934f-5a13f7c7eeba', false, false, false, 'pc-cntt-001'),

-- Tài khoản kiểm thử biên độ: Tên dài test vỡ khung UI (250+ ký tự)
('e2222222-2222-2222-2222-222222222222', 'user_long_name', 'GS.TS. Nguyễn Hoàng Công Tằng Tôn Nữ Long Đong Lận Đận Tìm Kiếm Tên Thật Dài Để Test Vỡ Khung Giao Diện Responsive Và Tràn Bảng Danh Sách Người Dùng Trên Tất Cả Thiết Bị Di Động Và Máy Tính Bảng 2026', 'longname.test@iuh.edu.vn', '0909999002', '$2a$10$FgQTAx8LXs76zqMIexWqi.cfmzb10mkkOodUOKZ4ydPAZTARoamAm', '07d76785-ced2-44f0-97f1-6d837d40954e', false, false, false, 'pc-qtkd-003'),

-- Tài khoản kiểm thử trạng thái: Bị khóa (Locked)
('e3333333-3333-3333-3333-333333333333', 'user_locked', 'ThS. Vũ Bị Khóa (Locked Persona)', 'locked.user@iuh.edu.vn', '0909999003', '$2a$10$FgQTAx8LXs76zqMIexWqi.cfmzb10mkkOodUOKZ4ydPAZTARoamAm', '07d76785-ced2-44f0-97f1-6d837d40954e', false, false, false, 'pc-qtkd-003'),

-- Tài khoản kiểm thử trạng thái: Chưa kích hoạt (Unactivated)
('e4444444-4444-4444-4444-444444444444', 'user_unactivated', 'CN. Đặng Chưa Kích Hoạt (Unactivated Persona)', 'unactivated.user@iuh.edu.vn', '0909999004', '$2a$10$FgQTAx8LXs76zqMIexWqi.cfmzb10mkkOodUOKZ4ydPAZTARoamAm', '53f27a95-9b92-4e29-8cb8-188890944936', false, false, false, null)
ON CONFLICT (user_id) DO UPDATE SET 
    personal_id = EXCLUDED.personal_id,
    full_name = EXCLUDED.full_name,
    email = EXCLUDED.email,
    password = EXCLUDED.password,
    department_id = EXCLUDED.department_id,
    is_manager = EXCLUDED.is_manager,
    is_party_member = EXCLUDED.is_party_member,
    party_cell_id = EXCLUDED.party_cell_id;

-- Cập nhật Bí thư Chi bộ vào ees_party_cells
UPDATE ees_party_cells SET secretary_id = '18545166-b3a5-4ec3-98e4-5858d4127772' WHERE id = 'pc-cntt-001';
UPDATE ees_party_cells SET secretary_id = '07a8d074-e7cd-4e12-bb7a-05f78f196401' WHERE id = 'pc-tchc-002';

-- ------------------------------------------------------------------------------
-- 7. BẢNG USER_ROLES (Insert Sequence: 7)
-- ------------------------------------------------------------------------------
INSERT INTO user_roles (user_id, role_name) VALUES
('07a8d074-e7cd-4e12-bb7a-05f78f196401', 'ADMIN'),
('07a8d074-e7cd-4e12-bb7a-05f78f196401', 'QUAN_TRI_VIEN_HE_THONG'),
('07a8d074-e7cd-4e12-bb7a-05f78f196401', 'ADMIN_TCHC'),
('4842a004-574f-4db9-baf9-c86099147f69', 'ADMIN'),
('4842a004-574f-4db9-baf9-c86099147f69', 'QUAN_TRI_VIEN_HE_THONG'),
('18545166-b3a5-4ec3-98e4-5858d4127772', 'TRUONG_KHOA'),
('18545166-b3a5-4ec3-98e4-5858d4127772', 'TRUONG_DON_VI'),
('18545166-b3a5-4ec3-98e4-5858d4127772', 'QUAN_TRI_VIEN_KHOA'),
('10930fa1-fc3c-48b3-a7de-38638c181f5b', 'TRUONG_KHOA'),
('10930fa1-fc3c-48b3-a7de-38638c181f5b', 'TRUONG_DON_VI'),
('1a3592eb-8fbb-40fd-948f-f6e8e3b542f6', 'GIANG_VIEN'),
('1a3592eb-8fbb-40fd-948f-f6e8e3b542f6', 'USER'),
('b5df06ef-c457-4549-b087-4acba7529f61', 'GIANG_VIEN'),
('b5df06ef-c457-4549-b087-4acba7529f61', 'USER'),
('3d68398f-867a-4427-a679-1f44616425bb', 'GIANG_VIEN'),
('3d68398f-867a-4427-a679-1f44616425bb', 'USER'),
('164112cd-4809-4f52-ad59-d6ef1bdedcde', 'GIANG_VIEN'),
('164112cd-4809-4f52-ad59-d6ef1bdedcde', 'USER'),
('f3fa0e3f-326d-49e9-9f22-540af1e7ef35', 'USER'),
('436ee4d2-1972-46ce-9b69-8a39caae69be', 'TV_HOI_DONG_TRUONG'),
('436ee4d2-1972-46ce-9b69-8a39caae69be', 'TV_HOI_DONG'),
('ea9bf567-f2e2-45a2-b80a-9a9220de3b04', 'TV_HOI_DONG_TRUONG'),
('51f28577-a7a3-451d-8a60-fdd31e964980', 'QUAN_TRI_VIEN_QLKH_HTQT'),
('b2222222-2222-2222-2222-222222222222', 'THU_KY'),
('b2222222-2222-2222-2222-222222222222', 'GIANG_VIEN'),
('c1111111-1111-1111-1111-111111111111', 'CHU_TICH_HD_TRUONG'),
('c1111111-1111-1111-1111-111111111111', 'TV_HOI_DONG_TRUONG'),
('e1111111-1111-1111-1111-111111111111', 'GIANG_VIEN'),
('e2222222-2222-2222-2222-222222222222', 'GIANG_VIEN'),
('e3333333-3333-3333-3333-333333333333', 'GIANG_VIEN'),
('e4444444-4444-4444-4444-444444444444', 'USER')
ON CONFLICT (user_id, role_name) DO NOTHING;

-- ------------------------------------------------------------------------------
-- 8. BẢNG EES_EVALUATION_PERIODS (Insert Sequence: 8)
-- ------------------------------------------------------------------------------
INSERT INTO ees_evaluation_periods (id, academic_year, name, start_date, personal_deadline, unit_deadline, end_date, status, created_by) VALUES
('17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', '2026-2027', 'Đánh giá, phân loại viên chức và xét thi đua năm học 2026-2027', '2027-06-01 00:00:00', '2027-07-10 17:00:00', '2027-07-20 16:00:00', '2027-07-31 23:59:59', 'OPEN', 'admin'),
('37e7aaea-edbd-4595-916a-9821b123f549', '2027-2028', 'Đánh giá, phân loại viên chức và xét thi đua năm học 2027-2028 (Dự thảo)', '2028-06-01 00:00:00', '2028-07-10 17:00:00', '2028-07-20 16:00:00', '2028-07-31 23:59:59', 'DRAFT', 'admin'),
('period-2025-2026-uuid', '2025-2026', 'Đánh giá, phân loại viên chức và xét thi đua năm học 2025-2026 (Lưu trữ)', '2026-06-01 00:00:00', '2026-07-10 17:00:00', '2026-07-20 16:00:00', '2026-07-31 23:59:59', 'ARCHIVED', 'admin'),
('period-2024-2025-uuid', '2024-2025', 'Đánh giá, phân loại viên chức và xét thi đua năm học 2024-2025 (Đã đóng)', '2025-06-01 00:00:00', '2025-07-10 17:00:00', '2025-07-20 16:00:00', '2025-07-31 23:59:59', 'CLOSED', 'admin')
ON CONFLICT (id) DO UPDATE SET 
    academic_year = EXCLUDED.academic_year,
    name = EXCLUDED.name,
    start_date = EXCLUDED.start_date,
    personal_deadline = EXCLUDED.personal_deadline,
    unit_deadline = EXCLUDED.unit_deadline,
    end_date = EXCLUDED.end_date,
    status = EXCLUDED.status;

-- ------------------------------------------------------------------------------
-- 9. BẢNG EES_RULE_SETS (Insert Sequence: 9)
-- ------------------------------------------------------------------------------
INSERT INTO ees_rule_sets (id, rule_version, period_id, parameters_json, description, is_active, created_by) VALUES
('d502fb90-335c-443a-aafe-2906c7294751', 'CV882-V1', '17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', 
 '{"minMonthsANormal": 10, "maxMonthsBNormal": 2, "allowAnyMonthCOrD": false, "requireTeachingQuotaMet": true, "requireNckhQuotaMet": true, "maxAllowedDisciplinePersonalLdtt": "NONE", "unitCeilingPercentage": 15, "universityCeilingPercentage": 20, "minLdttForOneCstdcs": 7, "requireApprovedInnovationForCstdcs": true, "collectiveMinCompletedStaffPercent": 100.0, "collectiveLdttMinLdttStaffPercent": 70.0, "maxAllowedDisciplineCollectiveLdtt": "REPRIMAND", "collectiveLdxsMinLdttStaffPercent": 70.0, "collectiveLdxsMinCstdcsCount": 1, "maxAllowedDisciplineCollectiveLdxs": "NONE"}'::jsonb, 
 'Bộ quy tắc đánh giá thi đua chuẩn theo Công văn 882/ĐHCN-TCHC năm học 2026-2027', true, 'admin'),
('ruleset-2025-v0', 'CV882-V0', 'period-2025-2026-uuid', 
 '{"minMonthsANormal": 10, "maxMonthsBNormal": 2, "allowAnyMonthCOrD": false, "requireTeachingQuotaMet": true, "requireNckhQuotaMet": true, "maxAllowedDisciplinePersonalLdtt": "NONE", "unitCeilingPercentage": 15, "universityCeilingPercentage": 20, "minLdttForOneCstdcs": 7, "requireApprovedInnovationForCstdcs": true, "collectiveMinCompletedStaffPercent": 100.0, "collectiveLdttMinLdttStaffPercent": 70.0, "maxAllowedDisciplineCollectiveLdtt": "REPRIMAND", "collectiveLdxsMinLdttStaffPercent": 70.0, "collectiveLdxsMinCstdcsCount": 1, "maxAllowedDisciplineCollectiveLdxs": "NONE"}'::jsonb, 
 'Bộ quy tắc đánh giá thi đua năm học 2025-2026', false, 'admin')
ON CONFLICT (period_id, rule_version) DO UPDATE SET 
    parameters_json = EXCLUDED.parameters_json,
    is_active = EXCLUDED.is_active;

-- ------------------------------------------------------------------------------
-- 10. BẢNG EES_MONTHLY_RATINGS (Insert Sequence: 10)
-- ------------------------------------------------------------------------------
INSERT INTO ees_monthly_ratings (id, user_id, period_id, month, year, rating, note, created_by) VALUES
-- User 'giangvien' (1a3592eb-8fbb-40fd-948f-f6e8e3b542f6): 12 tháng loại A -> Đủ điều kiện CSTĐCS
('mr-gv-2026-08', '1a3592eb-8fbb-40fd-948f-f6e8e3b542f6', '17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', 8, 2026, 'A', 'Đạt loại A', 'admin'),
('mr-gv-2026-09', '1a3592eb-8fbb-40fd-948f-f6e8e3b542f6', '17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', 9, 2026, 'A', 'Đạt loại A', 'admin'),
('mr-gv-2026-10', '1a3592eb-8fbb-40fd-948f-f6e8e3b542f6', '17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', 10, 2026, 'A', 'Đạt loại A', 'admin'),
('mr-gv-2026-11', '1a3592eb-8fbb-40fd-948f-f6e8e3b542f6', '17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', 11, 2026, 'A', 'Đạt loại A', 'admin'),
('mr-gv-2026-12', '1a3592eb-8fbb-40fd-948f-f6e8e3b542f6', '17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', 12, 2026, 'A', 'Đạt loại A', 'admin'),
('mr-gv-2027-01', '1a3592eb-8fbb-40fd-948f-f6e8e3b542f6', '17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', 1, 2027, 'A', 'Đạt loại A', 'admin'),
('mr-gv-2027-02', '1a3592eb-8fbb-40fd-948f-f6e8e3b542f6', '17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', 2, 2027, 'A', 'Đạt loại A', 'admin'),
('mr-gv-2027-03', '1a3592eb-8fbb-40fd-948f-f6e8e3b542f6', '17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', 3, 2027, 'A', 'Đạt loại A', 'admin'),
('mr-gv-2027-04', '1a3592eb-8fbb-40fd-948f-f6e8e3b542f6', '17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', 4, 2027, 'A', 'Đạt loại A', 'admin'),
('mr-gv-2027-05', '1a3592eb-8fbb-40fd-948f-f6e8e3b542f6', '17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', 5, 2027, 'A', 'Đạt loại A', 'admin'),
('mr-gv-2027-06', '1a3592eb-8fbb-40fd-948f-f6e8e3b542f6', '17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', 6, 2027, 'A', 'Đạt loại A', 'admin'),
('mr-gv-2027-07', '1a3592eb-8fbb-40fd-948f-f6e8e3b542f6', '17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', 7, 2027, 'A', 'Đạt loại A', 'admin'),

-- User '01003002' (ThS. Trần Thị Giảng 2): 12 tháng loại A -> Đủ điều kiện LĐTT
('mr-gv2-2026-08', '3d68398f-867a-4427-a679-1f44616425bb', '17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', 8, 2026, 'A', 'Đạt loại A', 'admin'),
('mr-gv2-2026-09', '3d68398f-867a-4427-a679-1f44616425bb', '17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', 9, 2026, 'A', 'Đạt loại A', 'admin'),
('mr-gv2-2026-10', '3d68398f-867a-4427-a679-1f44616425bb', '17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', 10, 2026, 'A', 'Đạt loại A', 'admin'),
('mr-gv2-2026-11', '3d68398f-867a-4427-a679-1f44616425bb', '17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', 11, 2026, 'A', 'Đạt loại A', 'admin'),
('mr-gv2-2026-12', '3d68398f-867a-4427-a679-1f44616425bb', '17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', 12, 2026, 'A', 'Đạt loại A', 'admin'),
('mr-gv2-2027-01', '3d68398f-867a-4427-a679-1f44616425bb', '17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', 1, 2027, 'A', 'Đạt loại A', 'admin'),
('mr-gv2-2027-02', '3d68398f-867a-4427-a679-1f44616425bb', '17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', 2, 2027, 'A', 'Đạt loại A', 'admin'),
('mr-gv2-2027-03', '3d68398f-867a-4427-a679-1f44616425bb', '17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', 3, 2027, 'A', 'Đạt loại A', 'admin'),
('mr-gv2-2027-04', '3d68398f-867a-4427-a679-1f44616425bb', '17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', 4, 2027, 'A', 'Đạt loại A', 'admin'),
('mr-gv2-2027-05', '3d68398f-867a-4427-a679-1f44616425bb', '17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', 5, 2027, 'A', 'Đạt loại A', 'admin'),
('mr-gv2-2027-06', '3d68398f-867a-4427-a679-1f44616425bb', '17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', 6, 2027, 'A', 'Đạt loại A', 'admin'),
('mr-gv2-2027-07', '3d68398f-867a-4427-a679-1f44616425bb', '17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', 7, 2027, 'A', 'Đạt loại A', 'admin'),

-- User '01003003' (ThS. Hoàng Văn Rớt): Tháng 11 loại C -> RỚT LĐTT theo Case 1.3.3
('mr-gv3-2026-08', '164112cd-4809-4f52-ad59-d6ef1bdedcde', '17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', 8, 2026, 'A', 'Đạt loại A', 'admin'),
('mr-gv3-2026-09', '164112cd-4809-4f52-ad59-d6ef1bdedcde', '17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', 9, 2026, 'B', 'Đạt loại B', 'admin'),
('mr-gv3-2026-10', '164112cd-4809-4f52-ad59-d6ef1bdedcde', '17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', 10, 2026, 'A', 'Đạt loại A', 'admin'),
('mr-gv3-2026-11', '164112cd-4809-4f52-ad59-d6ef1bdedcde', '17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', 11, 2026, 'C', 'Xếp loại C - Vi phạm quy chế thi', 'admin'),
('mr-gv3-2026-12', '164112cd-4809-4f52-ad59-d6ef1bdedcde', '17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', 12, 2026, 'B', 'Đạt loại B', 'admin'),
('mr-gv3-2027-01', '164112cd-4809-4f52-ad59-d6ef1bdedcde', '17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', 1, 2027, 'A', 'Đạt loại A', 'admin'),
('mr-gv3-2027-02', '164112cd-4809-4f52-ad59-d6ef1bdedcde', '17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', 2, 2027, 'B', 'Đạt loại B', 'admin'),
('mr-gv3-2027-03', '164112cd-4809-4f52-ad59-d6ef1bdedcde', '17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', 3, 2027, 'A', 'Đạt loại A', 'admin'),
('mr-gv3-2027-04', '164112cd-4809-4f52-ad59-d6ef1bdedcde', '17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', 4, 2027, 'B', 'Đạt loại B', 'admin'),
('mr-gv3-2027-05', '164112cd-4809-4f52-ad59-d6ef1bdedcde', '17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', 5, 2027, 'A', 'Đạt loại A', 'admin'),
('mr-gv3-2027-06', '164112cd-4809-4f52-ad59-d6ef1bdedcde', '17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', 6, 2027, 'B', 'Đạt loại B', 'admin'),
('mr-gv3-2027-07', '164112cd-4809-4f52-ad59-d6ef1bdedcde', '17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', 7, 2027, 'B', 'Đạt loại B', 'admin')
ON CONFLICT (user_id, period_id, month, year) DO UPDATE SET 
    rating = EXCLUDED.rating,
    note = EXCLUDED.note;

-- ------------------------------------------------------------------------------
-- 11. BẢNG EES_DISCIPLINE_RECORDS (Insert Sequence: 11)
-- ------------------------------------------------------------------------------
INSERT INTO ees_discipline_records (id, user_id, department_id, decision_number, discipline_level, effective_from, effective_to, reason, issued_by) VALUES
('disc-2026-001', '164112cd-4809-4f52-ad59-d6ef1bdedcde', '5ae02ed8-5bec-49eb-934f-5a13f7c7eeba', 
 '105/QĐ-ĐHCN-TCHC', 'WARNING', '2026-10-15', '2027-10-14', 
 'Vi phạm nghiêm trọng quy chế coi thi và chấm điểm học phần Tin học đại cương học kỳ 1 năm học 2026-2027', 
 'Hiệu trưởng Trường ĐHCN TP.HCM')
ON CONFLICT (id) DO UPDATE SET 
    discipline_level = EXCLUDED.discipline_level,
    reason = EXCLUDED.reason;

-- ------------------------------------------------------------------------------
-- 12. BẢNG EES_PERSONAL_EVALUATIONS (Insert Sequence: 12)
-- ------------------------------------------------------------------------------
INSERT INTO ees_personal_evaluations (id, period_id, user_id, form_type, status, self_rating, registered_titles_json, strengths, weaknesses, remedies, criteria_scores_json, is_proxy, is_manager, is_party_member, party_cell_id, return_reason, submitted_at, created_by) VALUES
-- 1. SUBMITTED: Happy path của giangvien (TS. Nguyễn Văn Giảng)
('eval-gv-submitted-001', '17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', '1a3592eb-8fbb-40fd-948f-f6e8e3b542f6', 
 'MAU_01_VIEN_CHUC', 'SUBMITTED', 'HOAN_THANH_XUAT_SAC_NHIEM_VU', 
 '["TITLE_LDTT_CN", "TITLE_CSTDCS"]'::jsonb, 
 'Hoàn thành 120% định mức giờ giảng, có 02 bài báo ISI/Scopus và 01 sáng kiến cấp trường được công nhận.', 
 'Cần đầu tư thêm thời gian hướng dẫn sinh viên nghiên cứu khoa học đạt giải cao.', 
 'Tăng cường ứng dụng AI trong phương pháp giảng dạy tích cực và xây dựng học liệu số.', 
 '{"criteria_I": 30, "criteria_II": 40, "criteria_III": 30, "total": 100}'::jsonb, 
 false, false, false, 'pc-cntt-001', null, '2027-07-05 14:30:00', 'giangvien'),

-- 2. DRAFT: Hồ sơ đang lưu tạm của giangvien2 (ThS. Trần Thị Giảng 2)
('e5c40ffe-9f64-42cc-8ca9-2aec9c9a87f6', '17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', '3d68398f-867a-4427-a679-1f44616425bb', 
 'MAU_01_VIEN_CHUC', 'DRAFT', 'HOAN_THANH_TOT_NHIEM_VU', 
 '["TITLE_LDTT_CN"]'::jsonb, 
 'Thực hiện đầy đủ nhiệm vụ giảng dạy và công tác cố vấn học tập cho 2 lớp sinh viên.', 
 'Chưa có bài báo khoa học quốc tế trong năm học.', 
 'Tham gia viết bài báo cho hội nghị khoa học quốc tế uy tín trong học kỳ tới.', 
 '{"criteria_I": 25, "criteria_II": 35, "criteria_III": 25, "total": 85}'::jsonb, 
 false, false, false, 'pc-cntt-001', null, null, '01003002'),

-- 3. PARTY_REVIEWED: Hồ sơ của Cán bộ Quản lý đã qua Chi bộ nhận xét (Trưởng khoa CNTT)
('eval-dean-party-003', '17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', '18545166-b3a5-4ec3-98e4-5858d4127772', 
 'MAU_01_VIEN_CHUC', 'PARTY_REVIEWED', 'HOAN_THANH_XUAT_SAC_NHIEM_VU', 
 '["TITLE_LDTT_CN", "TITLE_CSTDCS"]'::jsonb, 
 'Lãnh đạo Khoa CNTT hoàn thành vượt mức các chỉ tiêu tuyển sinh, kiểm định ABET và nghiên cứu khoa học.', 
 'Khối lượng công việc quản lý lớn nên thời gian nghiên cứu trực tiếp còn hạn chế.', 
 'Phân cấp ủy quyền quản lý mạnh hơn cho các Phó trưởng khoa và Trưởng bộ môn.', 
 '{"criteria_I": 30, "criteria_II": 40, "criteria_III": 30, "total": 100}'::jsonb, 
 false, true, true, 'pc-cntt-001', null, '2027-07-02 10:00:00', 'qtv_khoa'),

-- 4. UNIT_REVIEWED: Hồ sơ Thư ký đã được Đơn vị họp bình xét
('eval-sec-unit-004', '17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', 'b2222222-2222-2222-2222-222222222222', 
 'MAU_01_VIEN_CHUC', 'UNIT_REVIEWED', 'HOAN_THANH_TOT_NHIEM_VU', 
 '["TITLE_LDTT_CN"]'::jsonb, 
 'Thực hiện chu đáo công tác văn phòng khoa, hoàn thành 100% định mức giờ giảng dạy.', 
 'Kỹ năng quản trị hệ thống phần mềm mới còn cần bồi dưỡng thêm.', 
 'Tham gia khóa tập huấn nghiệp vụ chuyển đổi số của nhà trường.', 
 '{"criteria_I": 28, "criteria_II": 36, "criteria_III": 26, "total": 90}'::jsonb, 
 false, false, true, 'pc-cntt-001', null, '2027-07-04 09:15:00', 'secretary_cntt'),

-- 5. FINAL_APPROVED: Hồ sơ Chuyên viên hành chính đã được Ban Giám hiệu / Thường trực phê duyệt
('eval-staff-appr-005', '17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', 'f3fa0e3f-326d-49e9-9f22-540af1e7ef35', 
 'MAU_02_NGUOI_LAO_DONG', 'FINAL_APPROVED', 'HOAN_THANH_TOT_NHIEM_VU', 
 '["TITLE_LDTT_CN"]'::jsonb, 
 'Xử lý văn bản đi đến chính xác, kịp thời, không có sai sót văn thư.', 
 'Đôi lúc tốc độ phản hồi email sinh viên vào mùa cao điểm còn chậm.', 
 'Áp dụng hệ thống phân luồng tự động để giải quyết thủ tục nhanh chóng hơn.', 
 '{"criteria_I": 28, "criteria_II": 37, "criteria_III": 25, "total": 90}'::jsonb, 
 false, false, false, 'pc-tchc-002', null, '2027-07-01 16:00:00', 'chuyenvien'),

-- 6. RETURNED: Hồ sơ bị Trưởng đơn vị trả về yêu cầu bổ sung minh chứng
('eval-gv3-ret-006', '17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', '164112cd-4809-4f52-ad59-d6ef1bdedcde', 
 'MAU_01_VIEN_CHUC', 'RETURNED', 'HOAN_THANH_NHIEM_VU', 
 '[]'::jsonb, 
 'Tham gia giảng dạy các lớp học phần được phân công trong năm học.', 
 'Còn vi phạm quy chế coi thi dẫn đến bị Hội đồng kỷ luật xử lý.', 
 'Nghiêm túc rút kinh nghiệm sâu sắc và chấp hành đúng quy định khảo thí của Trường.', 
 '{"criteria_I": 15, "criteria_II": 25, "criteria_III": 15, "total": 55}'::jsonb, 
 false, false, false, 'pc-cntt-001', 
 'Hồ sơ có phát sinh Quyết định kỷ luật Cảnh cáo số 105/QĐ-ĐHCN-TCHC; yêu cầu bổ sung bản tự kiểm điểm và điều chỉnh đăng ký thi đua.', 
 '2027-07-08 11:20:00', '01003003')
ON CONFLICT (period_id, user_id) DO UPDATE SET 
    status = EXCLUDED.status,
    self_rating = EXCLUDED.self_rating,
    registered_titles_json = EXCLUDED.registered_titles_json,
    return_reason = EXCLUDED.return_reason,
    submitted_at = EXCLUDED.submitted_at;

-- ------------------------------------------------------------------------------
-- 13. BẢNG EES_PARTY_CELL_REVIEWS (Insert Sequence: 13)
-- ------------------------------------------------------------------------------
INSERT INTO ees_party_cell_reviews (id, evaluation_id, party_cell_id, reviewer_id, political_moral_assessment, leadership_assessment, suggested_rating) VALUES
('pcr-dean-001', 'eval-dean-party-003', 'pc-cntt-001', '18545166-b3a5-4ec3-98e4-5858d4127772', 
 'Đồng chí có lập trường tư tưởng chính trị kiên định, thực hiện nghiêm túc Nghị quyết TW4 và Chỉ thị 05; gương mẫu trong lối sống và tác phong sư phạm.', 
 'Có tầm nhìn chiến lược trong lãnh đạo khoa; phát huy dân chủ, quy tụ được đội ngũ giảng viên có trình độ cao, đoàn kết nội bộ vững chắc.', 
 'HOAN_THANH_XUAT_SAC_NHIEM_VU')
ON CONFLICT (evaluation_id) DO UPDATE SET 
    suggested_rating = EXCLUDED.suggested_rating,
    political_moral_assessment = EXCLUDED.political_moral_assessment;

-- ------------------------------------------------------------------------------
-- 14. BẢNG EES_PERSONAL_CVS (Insert Sequence: 14)
-- ------------------------------------------------------------------------------
INSERT INTO ees_personal_cvs (id, evaluation_id, user_id, academic_year, cv_type, current_position, current_academic_rank, current_degree, salary_grade_encrypted, family_circumstance_encrypted, health_status_encrypted, assets_and_income_encrypted, foreign_relations_encrypted) VALUES
('cv-gv-001', 'eval-gv-submitted-001', '1a3592eb-8fbb-40fd-948f-f6e8e3b542f6', '2026-2027', 'MAU_09_VIEN_CHUC', 
 'Giảng viên chính', 'Không', 'Tiến sĩ Khoa học Máy tính', 
 'ENC:AES256:V1:grade=III:step=4:coef=4.00', 
 'ENC:AES256:V1:family_status=normal:dependents=2', 
 'ENC:AES256:V1:health_rating=Loai_I', 
 'ENC:AES256:V1:income_declared_true', 
 'ENC:AES256:V1:none_foreign_relations'),
('cv-staff-002', 'eval-staff-appr-005', 'f3fa0e3f-326d-49e9-9f22-540af1e7ef35', '2026-2027', 'MAU_10_NGUOI_LAO_DONG', 
 'Chuyên viên Văn phòng', 'Không', 'Cử nhân Quản trị Văn phòng', 
 'ENC:AES256:V1:grade=IV:step=2:coef=2.67', 
 'ENC:AES256:V1:family_status=normal:dependents=1', 
 'ENC:AES256:V1:health_rating=Loai_I', 
 'ENC:AES256:V1:income_declared_true', 
 'ENC:AES256:V1:none_foreign_relations')
ON CONFLICT (evaluation_id) DO UPDATE SET 
    current_position = EXCLUDED.current_position,
    current_degree = EXCLUDED.current_degree;

-- ------------------------------------------------------------------------------
-- 15. BẢNG EES_UNIT_EVALUATIONS (Insert Sequence: 15)
-- ------------------------------------------------------------------------------
INSERT INTO ees_unit_evaluations (id, period_id, department_id, status, work_report_summary, criteria_scores_json, total_self_score, proposed_rating, max_discipline_severity, is_rating_capped, rating_cap, cap_reason, meeting_minutes_summary, meeting_date, attendee_count, total_staff_count, vote_ratio, appraisal_score, appraisal_rating, appraisal_comment, version, submitted_at, submitted_by, created_at, updated_at) VALUES
-- Khoa CNTT: Tự chấm 97.0 điểm nhưng bị khống chế trần do có cán bộ kỷ luật Cảnh cáo
('2725c74c-b1e9-4347-84a7-b3b1c039c1bd', '17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', '5ae02ed8-5bec-49eb-934f-5a13f7c7eeba', 
 'SUBMITTED', 
 'Báo cáo tổng kết công tác năm học 2026-2027 của Khoa CNTT: Hoàn thành vượt mức kế hoạch đào tạo, kiểm định chất lượng và bài báo khoa học.', 
 '{"criteria_I": 20.0, "criteria_II": 58.0, "criteria_III": 19.0, "total": 97.0}', 
 97.0, 'HOAN_THANH_NHIEM_VU', 'WARNING', true, 'HOAN_THANH_NHIEM_VU', 
 'Cảnh Báo Khống Chế Trần Xếp Loại Do Kỷ Luật: WARNING (QĐ 105/QĐ-ĐHCN-TCHC). Mức xếp loại tối đa cho phép: HOAN_THANH_NHIEM_VU theo quy định CV 882.', 
 'Biên bản họp kiểm điểm tập thể ngày 15/07/2027: 100% cán bộ dự họp nhất trí với mức xếp loại theo đúng quy chế.', 
 '2027-07-15', 45, 45, 100.0, null, null, null, 1, '2027-07-16 10:30:00', '18545166-b3a5-4ec3-98e4-5858d4127772', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),

-- Khoa QTKD: Hoàn thành xuất sắc nhiệm vụ (Không có kỷ luật)
('unit-eval-qtkd-002', '17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', '07d76785-ced2-44f0-97f1-6d837d40954e', 
 'APPROVED', 
 'Báo cáo tổng kết năm học Khoa QTKD: Hoàn thành xuất sắc mọi nhiệm vụ được giao.', 
 '{"criteria_I": 20.0, "criteria_II": 56.5, "criteria_III": 19.0, "total": 95.5}', 
 95.5, 'HOAN_THANH_XUAT_SAC_NHIEM_VU', null, false, null, null, 
 'Biên bản họp Khoa QTKD ngày 14/07/2027.', 
 '2027-07-14', 30, 30, 100.0, 96.0, 'HOAN_THANH_XUAT_SAC_NHIEM_VU', 'Hội đồng thống nhất mức xuất sắc.', 2, '2027-07-15 08:30:00', 'qtv_khoa', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),

-- Khoa Cơ khí: Trạng thái DRAFT (Đang dự thảo chấm điểm)
('unit-eval-ck-003', '17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', '53f27a95-9b92-4e29-8cb8-188890944936', 
 'DRAFT', 
 'Dự thảo báo cáo tổng kết Khoa Cơ khí.', 
 '{"criteria_I": 18.0, "criteria_II": 48.0, "criteria_III": 16.0, "total": 82.0}', 
 82.0, 'HOAN_THANH_TOT_NHIEM_VU', null, false, null, null, null, null, 0, 35, 0.0, null, null, null, 0, null, null, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
ON CONFLICT (period_id, department_id) DO UPDATE SET 
    status = EXCLUDED.status,
    total_self_score = EXCLUDED.total_self_score,
    proposed_rating = EXCLUDED.proposed_rating,
    is_rating_capped = EXCLUDED.is_rating_capped,
    rating_cap = EXCLUDED.rating_cap,
    cap_reason = EXCLUDED.cap_reason,
    updated_at = CURRENT_TIMESTAMP;

-- ------------------------------------------------------------------------------
-- 16. BẢNG EES_EMULATION_DOSSIERS (Insert Sequence: 16)
-- ------------------------------------------------------------------------------
INSERT INTO ees_emulation_dossiers (id, period_id, department_id, status, proposal_number, proposal_date, unit_title_proposed, meeting_minutes_number, meeting_date, attendee_count, absent_count, total_eligible_ldtt, cstdcs_quota, cstdcs_nominated_count, is_ceiling_exceeded, has_exception_explanation, exception_explanation_text, exception_attachment_url, scanned_proposal_url, scanned_minutes_url, version, submitted_at, submitted_by, created_at, updated_at) VALUES
-- Khoa CNTT: Vượt trần 4/3 CSTĐCS kèm giải trình đặc cách (Soft-block)
('a6162566-d8f3-4910-97af-62146cbd112d', '17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', '5ae02ed8-5bec-49eb-934f-5a13f7c7eeba', 
 'PENDING_COUNCIL_EXCEPTION', 
 '01/TTr-CNTT', '2027-07-18', 'TAP_THE_LAO_DONG_XUAT_SAC', 
 '02/BB-CNTT', '2027-07-17', 42, 3, 
 25, 3, 4, true, true, 
 'Khoa CNTT có 01 cá nhân đạt thành tích nghiên cứu khoa học đột xuất mang tầm quốc tế (02 công bố ISI Q1 Impact Factor > 8.0 và 01 Giải thưởng Khoa học Công nghệ cấp Bộ). Đơn vị kính trình Hội đồng cấp Trường xem xét đặc cách chỉ tiêu CSTĐCS thứ 4 theo Khoản 3 Điều 4 CV 882.', 
 '/uploads/dossiers/2027/giai_trinh_dac_cach_cstdcs_cntt.pdf', 
 '/uploads/dossiers/2027/to_trinh_01_signed_cntt.pdf', 
 '/uploads/dossiers/2027/bien_ban_02_signed_cntt.pdf', 
 1, '2027-07-19 14:00:00', '18545166-b3a5-4ec3-98e4-5858d4127772', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),

-- Khoa QTKD: Hồ sơ chuẩn trong trần (20 LĐTT, trần 3, đề xuất 2 -> Hợp lệ -> COUNCIL_APPROVED)
('dossier-qtkd-002', '17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', '07d76785-ced2-44f0-97f1-6d837d40954e', 
 'COUNCIL_APPROVED', 
 '01/TTr-QTKD', '2027-07-16', 'TAP_THE_LAO_DONG_TIEN_TIEN', 
 '02/BB-QTKD', '2027-07-15', 28, 2, 
 20, 3, 2, false, false, null, null, 
 '/uploads/dossiers/2027/to_trinh_qtkd.pdf', 
 '/uploads/dossiers/2027/bien_ban_qtkd.pdf', 
 2, '2027-07-17 11:00:00', 'qtv_khoa', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),

-- Khoa Cơ khí: Trạng thái DRAFT
('dossier-ck-003', '17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', '53f27a95-9b92-4e29-8cb8-188890944936', 
 'DRAFT', 
 '01/TTr-CK', '2027-07-18', 'NONE', 
 '02/BB-CK', '2027-07-18', 30, 5, 
 18, 2, 0, false, false, null, null, null, null, 0, null, null, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
ON CONFLICT (period_id, department_id) DO UPDATE SET 
    status = EXCLUDED.status,
    total_eligible_ldtt = EXCLUDED.total_eligible_ldtt,
    cstdcs_quota = EXCLUDED.cstdcs_quota,
    cstdcs_nominated_count = EXCLUDED.cstdcs_nominated_count,
    is_ceiling_exceeded = EXCLUDED.is_ceiling_exceeded,
    has_exception_explanation = EXCLUDED.has_exception_explanation,
    exception_explanation_text = EXCLUDED.exception_explanation_text,
    updated_at = CURRENT_TIMESTAMP;

-- ------------------------------------------------------------------------------
-- 17. BẢNG EES_EMULATION_NOMINATIONS (Insert Sequence: 17)
-- ------------------------------------------------------------------------------
INSERT INTO ees_emulation_nominations (id, dossier_id, user_id, nomination_type, award_title, is_recommended, vote_count, vote_total, vote_percentage, note, created_at, updated_at) VALUES
-- 1. giangvien (TS. Nguyễn Văn Giảng): Đề xuất CSTĐCS (Biểu quyết 41/42 = 97.6%)
('nom-cntt-001', 'a6162566-d8f3-4910-97af-62146cbd112d', '1a3592eb-8fbb-40fd-948f-f6e8e3b542f6', 'INDIVIDUAL', 'CHIEN_SI_THI_DUA_CO_SO', true, 41, 42, 97.6, 'Đạt sáng kiến cấp trường và 2 bài Q1', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
-- 2. qtv_khoa (TS. Lê Quản Trị Khoa): Đề xuất CSTĐCS (Biểu quyết 42/42 = 100%)
('nom-cntt-002', 'a6162566-d8f3-4910-97af-62146cbd112d', '18545166-b3a5-4ec3-98e4-5858d4127772', 'INDIVIDUAL', 'CHIEN_SI_THI_DUA_CO_SO', true, 42, 42, 100.0, 'Hoàn thành xuất sắc nhiệm vụ quản lý', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
-- 3. secretary_cntt: Đề xuất CSTĐCS (Biểu quyết 39/42 = 92.8%)
('nom-cntt-003', 'a6162566-d8f3-4910-97af-62146cbd112d', 'b2222222-2222-2222-2222-222222222222', 'INDIVIDUAL', 'CHIEN_SI_THI_DUA_CO_SO', true, 39, 42, 92.8, 'Sáng kiến cải tiến hành chính số', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
-- 4. 01004001 (PGS.TS. Trần Thị Hội Đồng): Đề xuất CSTĐCS vượt trần giải trình (Biểu quyết 40/42 = 95.2%)
('nom-cntt-004', 'a6162566-d8f3-4910-97af-62146cbd112d', '436ee4d2-1972-46ce-9b69-8a39caae69be', 'INDIVIDUAL', 'CHIEN_SI_THI_DUA_CO_SO', true, 40, 42, 95.2, 'Ứng viên đề xuất đặc cách vượt trần', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
-- 5. giangvien2 (ThS. Trần Thị Giảng 2): Đề xuất LĐTT (Biểu quyết 42/42 = 100%)
('nom-cntt-005', 'a6162566-d8f3-4910-97af-62146cbd112d', '3d68398f-867a-4427-a679-1f44616425bb', 'INDIVIDUAL', 'LAO_DONG_TIEN_TIEN', true, 42, 42, 100.0, 'Đủ 12 tháng A, hoàn thành tốt nhiệm vụ', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
-- 6. Tập thể Khoa CNTT: Đề xuất Tập thể Lao động Xuất sắc
('nom-cntt-006', 'a6162566-d8f3-4910-97af-62146cbd112d', null, 'COLLECTIVE', 'TAP_THE_LAO_DONG_XUAT_SAC', true, 42, 42, 100.0, 'Tập thể dẫn đầu phong trào thi đua', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
ON CONFLICT (id) DO UPDATE SET 
    award_title = EXCLUDED.award_title,
    vote_percentage = EXCLUDED.vote_percentage,
    note = EXCLUDED.note,
    updated_at = CURRENT_TIMESTAMP;

-- ------------------------------------------------------------------------------
-- 18. BẢNG EES_AUDIT_LOGS (Insert Sequence: 18)
-- ------------------------------------------------------------------------------
INSERT INTO ees_audit_logs (id, actor_id, actor_role, action_type, target_entity_type, target_entity_id, ip_address, user_agent, status, details_json, created_at) VALUES
('audit-001', 'admin', 'ADMIN_TCHC', 'IMPORT_MONTHLY_RATINGS', 'EvaluationPeriod', '17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', '192.168.1.10', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64)', 'SUCCESS', '{"totalRows": 24, "successCount": 24, "errorCount": 0, "fileHash": "sha256_d8e7a6..."}'::jsonb, '2027-06-05 09:30:00'),
('audit-002', 'admin', 'ADMIN_TCHC', 'PERIOD_STATE_CHANGED', 'EvaluationPeriod', '17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', '192.168.1.10', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64)', 'SUCCESS', '{"oldStatus": "DRAFT", "newStatus": "OPEN", "reason": "Chính thức mở cổng kê khai cá nhân"}'::jsonb, '2027-06-01 08:00:00'),
('audit-003', 'giangvien', 'GIANG_VIEN', 'SUBMIT_PERSONAL_EVAL', 'PersonalEvaluation', 'eval-gv-submitted-001', '14.161.22.45', 'Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7)', 'SUCCESS', '{"formType": "MAU_01_VIEN_CHUC", "selfRating": "HOAN_THANH_XUAT_SAC_NHIEM_VU", "registeredTitlesCount": 2}'::jsonb, '2027-07-05 14:30:00'),
('audit-004', 'qtv_khoa', 'TRUONG_KHOA', 'SUBMIT_EMULATION_DOSSIER', 'EmulationDossier', 'dossier-cntt-001', '118.69.182.11', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64)', 'SUCCESS', '{"quota": 3, "nominated": 4, "isCeilingExceeded": true, "hasException": true}'::jsonb, '2027-07-19 14:00:00'),
('audit-005', 'admin', 'ADMIN_TCHC', 'COUNCIL_APPRAISE_EXCEPTION', 'EmulationDossier', 'dossier-cntt-001', '192.168.1.10', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64)', 'SUCCESS', '{"status": "PENDING_COUNCIL_EXCEPTION", "action": "Chuyển Hội đồng Trường xem xét đặc cách"}'::jsonb, '2027-07-21 09:00:00')
ON CONFLICT (id) DO UPDATE SET status = EXCLUDED.status;

-- ------------------------------------------------------------------------------
-- 18.1. BẢNG EES_COUNCIL_REVIEWS (Phase 4 - Thẩm định cấp Trường)
-- ------------------------------------------------------------------------------
INSERT INTO ees_council_reviews (id, dossier_id, period_id, department_id, reviewer_id, reviewer_name, review_status, comments, is_exception_accepted, exception_reason, reviewed_at) VALUES
('review-qtkd-001', 'dossier-qtkd-002', '17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', '07d76785-ced2-44f0-97f1-6d837d40954e', '07a8d074-e7cd-4e12-bb7a-05f78f196401', 'Quản Trị Viên Hệ Thống (Phòng TC-HC)', 'APPROVED', 'Hội đồng Trường thông qua hồ sơ đề xuất Khoa Quản trị kinh doanh đúng trần 15%.', false, null, '2027-07-22 10:00:00'),
('review-cntt-002', 'a6162566-d8f3-4910-97af-62146cbd112d', '17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', '5ae02ed8-5bec-49eb-934f-5a13f7c7eeba', '07a8d074-e7cd-4e12-bb7a-05f78f196401', 'Quản Trị Viên Hệ Thống (Phòng TC-HC)', 'PENDING', 'Hồ sơ Khoa CNTT đề xuất 4/3 CSTĐCS, có đơn giải trình đặc cách - chờ Hội đồng xem xét tại phiên họp.', false, null, null)
ON CONFLICT (id) DO UPDATE SET review_status = EXCLUDED.review_status, comments = EXCLUDED.comments;

-- ------------------------------------------------------------------------------
-- 18.2. BẢNG EES_PAPER_BALLOT_RESULTS (Phase 4 - Kết quả bỏ phiếu giấy)
-- ------------------------------------------------------------------------------
INSERT INTO ees_paper_ballot_results (id, period_id, nomination_id, user_id, department_id, nominee_name, award_title, total_votes, agree_votes, disagree_votes, vote_ratio, is_passed, ballot_scan_url, meeting_date, note) VALUES
('ballot-001', '17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', 'nom-cntt-001', '1a3592eb-8fbb-40fd-948f-f6e8e3b542f6', '5ae02ed8-5bec-49eb-934f-5a13f7c7eeba', 'TS. Nguyễn Văn Giảng', 'CHIEN_SI_THI_DUA_CO_SO', 15, 15, 0, 100.0, true, 'https://storage.iuh.edu.vn/ballots/2027/bb_kiem_phieu_cstdcs.pdf', '2027-07-25', 'Đạt tín nhiệm tuyệt đối 100%'),
('ballot-002', '17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', 'nom-cntt-002', '18545166-b3a5-4ec3-98e4-5858d4127772', '5ae02ed8-5bec-49eb-934f-5a13f7c7eeba', 'TS. Lê Quản Trị Khoa', 'CHIEN_SI_THI_DUA_CO_SO', 15, 14, 1, 93.3, true, 'https://storage.iuh.edu.vn/ballots/2027/bb_kiem_phieu_cstdcs.pdf', '2027-07-25', 'Đạt tỷ lệ tín nhiệm 93.3%'),
('ballot-003', '17f8dcd0-a3d2-4b3f-8105-716b85b3e7e1', 'nom-cntt-003', 'b2222222-2222-2222-2222-222222222222', '5ae02ed8-5bec-49eb-934f-5a13f7c7eeba', 'ThS. Trần Thị Thư Ký', 'CHIEN_SI_THI_DUA_CO_SO', 15, 13, 2, 86.7, true, 'https://storage.iuh.edu.vn/ballots/2027/bb_kiem_phieu_cstdcs.pdf', '2027-07-25', 'Đạt tỷ lệ tín nhiệm 86.7%')
ON CONFLICT (id) DO UPDATE SET total_votes = EXCLUDED.total_votes, agree_votes = EXCLUDED.agree_votes;

-- ------------------------------------------------------------------------------
-- 18.3. BẢNG EES_EMULATION_DECISIONS (Phase 4 - Quyết định khen thưởng mẫu cho đợt cũ)
-- ------------------------------------------------------------------------------
INSERT INTO ees_emulation_decisions (id, period_id, decision_number, sign_date, signer_name, signer_title, document_url, summary, total_ldtt_count, total_cstdcs_count, total_collective_count, status, issued_at) VALUES
('decision-2025-2026', 'period-2025-2026-uuid', '1050/QĐ-ĐHCN', '2026-07-30', 'GS.TS. Phan Hồng Hải', 'Hiệu trưởng', 'https://storage.iuh.edu.vn/decisions/2026/QD-1050-DHCN-KhenThuong.pdf', 'Quyết định công nhận danh hiệu thi đua và khen thưởng năm học 2025-2026', 42, 6, 3, 'ARCHIVED', '2026-07-30 15:00:00')
ON CONFLICT (period_id) DO UPDATE SET decision_number = EXCLUDED.decision_number, status = EXCLUDED.status;

-- ------------------------------------------------------------------------------
-- 19. BẢNG REGULATION (Insert Sequence: 19)
-- ------------------------------------------------------------------------------
INSERT INTO regulation (regulation_id, clause_number, title, content) VALUES
('reg-cv882', 'Điều 1-4', 'Công văn số 882/ĐHCN-TCHC về việc Đánh giá, phân loại và thi đua khen thưởng', 
 '{"text": "Quy định chi tiết tiêu chuẩn phân loại viên chức, tiêu chuẩn xét tặng danh hiệu Lao động tiên tiến, Chiến sĩ thi đua cơ sở, tỷ lệ trần khống chế 15% và ma trận xử lý kỷ luật."}'::jsonb)
ON CONFLICT (regulation_id) DO UPDATE SET title = EXCLUDED.title, content = EXCLUDED.content;

-- ------------------------------------------------------------------------------
-- 20. BẢNG INNOVATION_DECISION (Insert Sequence: 20)
-- ------------------------------------------------------------------------------
INSERT INTO innovation_decision (innovation_decision_id, decision_number, title, issued_date, content_guide, year_decision) VALUES
('dec-sk-2026-001', '88/QĐ-ĐHCN', 'Quyết định ban hành Quy định và Tiêu chí Đánh giá Sáng kiến năm học 2026-2027', '2026-09-15 08:30:00', 'Hướng dẫn chấm điểm và công nhận sáng kiến cải tiến kỹ thuật, quản lý giáo dục.', 2026)
ON CONFLICT (innovation_decision_id) DO UPDATE SET decision_number = EXCLUDED.decision_number, title = EXCLUDED.title;

-- ------------------------------------------------------------------------------
-- 21. BẢNG INNOVATION_ROUNDS (Insert Sequence: 21)
-- ------------------------------------------------------------------------------
INSERT INTO innovation_rounds (id, name, start_date, end_date, acedamic_year, innovation_round_status, innovation_decision_id, created_by) VALUES
('round-2026-2027-001', 'Đợt xét duyệt sáng kiến cấp cơ sở năm học 2026-2027', '2026-09-01 00:00:00', '2027-06-30 23:59:59', '2026-2027', 'ACTIVE', 'dec-sk-2026-001', 'admin'),
('round-2025-2026-002', 'Đợt xét duyệt sáng kiến năm học 2025-2026', '2025-09-01 00:00:00', '2026-06-30 23:59:59', '2025-2026', 'COMPLETED', null, 'admin'),
('round-2027-2028-003', 'Đợt xét duyệt sáng kiến năm học 2027-2028 (Dự thảo)', '2027-09-01 00:00:00', '2028-06-30 23:59:59', '2027-2028', 'DRAFT', null, 'admin')
ON CONFLICT (id) DO UPDATE SET 
    name = EXCLUDED.name,
    innovation_round_status = EXCLUDED.innovation_round_status;

-- ------------------------------------------------------------------------------
-- 22. BẢNG SCORING_CRITERIA (Insert Sequence: 22)
-- ------------------------------------------------------------------------------
INSERT INTO scoring_criteria (scoring_criteria_id, name, max_score, innovation_decision_id) VALUES
('crit-001', 'Tính mới và tính sáng tạo của sáng kiến', 40, 'dec-sk-2026-001'),
('crit-002', 'Khả năng áp dụng thực tiễn và nhân rộng mô hình', 35, 'dec-sk-2026-001'),
('crit-003', 'Hiệu quả kinh tế - xã hội và tác động giáo dục đào tạo', 25, 'dec-sk-2026-001')
ON CONFLICT (scoring_criteria_id) DO UPDATE SET name = EXCLUDED.name, max_score = EXCLUDED.max_score;

-- ------------------------------------------------------------------------------
-- 23. BẢNG SUB_CRITERIA (Insert Sequence: 23)
-- ------------------------------------------------------------------------------
INSERT INTO sub_criteria (sub_criteria_id, name, max_score, scoring_criteria_id) VALUES
('sub-001-1', 'Không trùng lặp với các giải pháp đã được công nhận trước đó', 20, 'crit-001'),
('sub-001-2', 'Có cải tiến kỹ thuật hoặc đổi mới phương pháp quản lý rõ rệt', 20, 'crit-001'),
('sub-002-1', 'Đã được triển khai thử nghiệm đạt kết quả tốt tại đơn vị', 20, 'crit-002'),
('sub-002-2', 'Có khả năng chuyển giao và áp dụng trong toàn trường', 15, 'crit-002'),
('sub-003-1', 'Tiết kiệm chi phí thời gian hoặc nâng cao năng suất lao động', 15, 'crit-003'),
('sub-003-2', 'Nâng cao chất lượng phục vụ người học và uy tín nhà trường', 10, 'crit-003')
ON CONFLICT (sub_criteria_id) DO UPDATE SET name = EXCLUDED.name, max_score = EXCLUDED.max_score;

-- ------------------------------------------------------------------------------
-- 24. BẢNG FORM_TEMPLATE (Insert Sequence: 24)
-- ------------------------------------------------------------------------------
INSERT INTO form_template (formt_template_id, name, template_type, target_audience, description, status, is_library_template, original_file_name, template_file_path, innovation_round_id, created_by) VALUES
('tmpl-sk-001', 'Bản mô tả sáng kiến cải tiến cấp cơ sở (Mẫu chuẩn IUH)', 'MAU_01_SK_CS', 'ALL', 'Biểu mẫu kê khai sáng kiến áp dụng từ năm học 2026-2027', 'ACTIVE', true, 'Mau_01_SK_CS.docx', '/templates/Mau_01_SK_CS.docx', 'round-2026-2027-001', 'admin')
ON CONFLICT (formt_template_id) DO UPDATE SET name = EXCLUDED.name;

-- ------------------------------------------------------------------------------
-- 25. BẢNG FORM_FIELD (Insert Sequence: 25)
-- ------------------------------------------------------------------------------
INSERT INTO form_field (form_field_id, field_key, label, field_type, required, order_index, placeholder, form_template_id) VALUES
('ff-001', 'title', 'Tên sáng kiến / giải pháp', 'TEXT', true, 1, 'Nhập tên sáng kiến súc tích, rõ ràng', 'tmpl-sk-001'),
('ff-002', 'field_category', 'Lĩnh vực áp dụng', 'SELECT', true, 2, 'Chọn lĩnh vực (Đào tạo, NCKH, Quản lý)', 'tmpl-sk-001'),
('ff-003', 'current_situation', 'Tình trạng giải pháp đã biết trước khi tạo ra sáng kiến', 'TEXTAREA', true, 3, 'Nêu rõ hạn chế của quy trình hoặc phần mềm cũ', 'tmpl-sk-001'),
('ff-004', 'novelty_description', 'Mô tả bản chất và tính mới của giải pháp', 'TEXTAREA', true, 4, 'Trình bày điểm cải tiến kỹ thuật nổi bật', 'tmpl-sk-001'),
('ff-005', 'efficiency_summary', 'Hiệu quả kinh tế - xã hội mang lại', 'TEXTAREA', true, 5, 'Dẫn chứng số liệu tiết kiệm thời gian, chi phí', 'tmpl-sk-001')
ON CONFLICT (form_field_id) DO UPDATE SET label = EXCLUDED.label;

-- ------------------------------------------------------------------------------
-- 26. BẢNG TEMPLATE_VERSION & TEMPLATE_FIELD (Insert Sequence: 26)
-- ------------------------------------------------------------------------------
INSERT INTO template_version (template_version_id, version_number, file_key, form_template_id) VALUES
('tv-001', 1, '/templates/Mau_01_SK_CS_v1.docx', 'tmpl-sk-001')
ON CONFLICT (template_version_id) DO UPDATE SET version_number = EXCLUDED.version_number;

INSERT INTO template_field (template_field_id, field_key, label, data_type, template_version_id) VALUES
('tf-001', 'title', 'Tên sáng kiến', 'TEXT', 'tv-001'),
('tf-002', 'field_category', 'Lĩnh vực', 'TEXT', 'tv-001'),
('tf-003', 'novelty_description', 'Tính mới', 'TEXT', 'tv-001')
ON CONFLICT (template_field_id) DO UPDATE SET data_type = EXCLUDED.data_type;

-- ------------------------------------------------------------------------------
-- 27. BẢNG INNOVATIONS (Insert Sequence: 27)
-- ------------------------------------------------------------------------------
INSERT INTO innovations (id, innovation_name, basic_text, status, is_score, innovation_round_id, user_id, created_by) VALUES
-- 1. FINAL_APPROVED: Sáng kiến của giangvien (TS. Nguyễn Văn Giảng) -> Cán bộ đủ điều kiện CSTĐCS (TC-UI-P01-ELIG-01)
('sk-cntt-001', 
 'Hệ thống Quản lý Giảng dạy Trực tuyến và Khảo thí Tích hợp Chữ ký số Chuẩn PKI/CA cho Trường Đại học Công nghiệp TP.HCM', 
 'Giải pháp tích hợp PKI/CA vào toàn bộ quy trình ký đề thi và nhập điểm thi trực tuyến, rút ngắn 80% thời gian xử lý hồ sơ khảo thí.', 
 'FINAL_APPROVED', true, 'round-2026-2027-001', '1a3592eb-8fbb-40fd-948f-f6e8e3b542f6', 'giangvien'),

-- 2. DRAFT: Sáng kiến đang soạn thảo
('sk-cntt-002', 
 'Ứng dụng Trí tuệ Nhân tạo hỗ trợ Tự động hóa Chấm điểm và Phân loại Thi đua theo CV 882', 
 'Hệ thống sử dụng mô hình học máy phân tích dữ liệu kê khai và phát hiện tự động các điểm bất hợp lý trong hồ sơ.', 
 'DRAFT', false, 'round-2026-2027-001', '1a3592eb-8fbb-40fd-948f-f6e8e3b542f6', 'giangvien'),

-- 3. SUBMITTED: Tiêu đề siêu dài test vỡ khung UI (Boundary test UI Responsive)
('sk-cntt-003', 
 'Giải pháp Tối ưu hóa Tiêu thụ Năng lượng trong Hệ thống Chiếu sáng Tự động Thông minh tại Giảng đường A-B-C-D-E-F-G-H và Khuôn viên IUH nhằm Tiết kiệm Ngân sách Nhà nước và Giảm phát thải Khí nhà kính Hướng tới Đại học Xanh (Green University)', 
 'Đề án IoT giám sát năng lượng toàn diện.', 
 'SUBMITTED', false, 'round-2026-2027-001', '3d68398f-867a-4427-a679-1f44616425bb', '01003002'),

-- 4. PENDING_KHOA_REVIEW: Đang chờ Hội đồng Khoa đánh giá
('sk-cntt-004', 
 'Nghiên cứu Cải tiến Quy trình Tiếp nhận và Xử lý Đơn thư Khiếu nại, Đề xuất của Cán bộ Viên chức qua Cổng Một cửa Điện tử', 
 'Chuẩn hóa quy trình hành chính cấp khoa sang trực tuyến 100%.', 
 'PENDING_KHOA_REVIEW', false, 'round-2026-2027-001', 'b2222222-2222-2222-2222-222222222222', 'secretary_cntt'),

-- 5. KHOA_REJECTED: Ký tự đặc biệt & XSS Payload test
('sk-cntt-005', 
 '<script>alert(''XSS_PAYLOAD_TEST'')</script> & Sáng kiến Bảo mật Mã nguồn An toàn Thông tin 2026', 
 'Kịch bản thử nghiệm lỗ hổng chèn mã độc vào form nhập liệu.', 
 'KHOA_REJECTED', false, 'round-2026-2027-001', 'e1111111-1111-1111-1111-111111111111', 'user_xss_boundary'),

-- 6. TRUONG_REJECTED: Không đạt cấp trường
('sk-cntt-006', 
 'Đề án Thí điểm Hệ thống Quản trị Đại học Số Tinh gọn', 
 'Hội đồng cấp Trường nhận xét tính mới chưa rõ ràng, đề xuất hoàn thiện thêm.', 
 'TRUONG_REJECTED', false, 'round-2026-2027-001', '18545166-b3a5-4ec3-98e4-5858d4127772', 'qtv_khoa')
ON CONFLICT (id) DO UPDATE SET 
    innovation_name = EXCLUDED.innovation_name,
    status = EXCLUDED.status;

-- ------------------------------------------------------------------------------
-- 28. BẢNG FORM_DATA (Insert Sequence: 28)
-- ------------------------------------------------------------------------------
INSERT INTO form_data (form_data_id, innovation_id, form_field_id, form_template_id, value) VALUES
('fd-001', 'sk-cntt-001', 'ff-001', 'tmpl-sk-001', '{"text": "Hệ thống Quản lý Giảng dạy Trực tuyến và Khảo thí Tích hợp Chữ ký số Chuẩn PKI/CA"}'::jsonb),
('fd-002', 'sk-cntt-001', 'ff-002', 'tmpl-sk-001', '{"text": "Ứng dụng Công nghệ thông tin & Đổi mới Quản lý giáo dục"}'::jsonb),
('fd-003', 'sk-cntt-001', 'ff-005', 'tmpl-sk-001', '{"text": "Tiết kiệm 50 triệu đồng tiền in ấn phôi đề thi mỗi học kỳ, loại bỏ hoàn toàn tình trạng thất lạc bài thi."}'::jsonb)
ON CONFLICT (form_data_id) DO UPDATE SET value = EXCLUDED.value;

-- ------------------------------------------------------------------------------
-- 29. BẢNG ATTACHMENTS (Insert Sequence: 29)
-- ------------------------------------------------------------------------------
INSERT INTO attachments (id, file_name, file_size, path_url, type, innovation_id) VALUES
('att-001', 'Bao_cao_mo_ta_giai_phap_PKI_CA.pdf', 2450120, '/storage/innovations/sk-cntt-001/mo_ta.pdf', 'PDF', 'sk-cntt-001'),
('att-002', 'Bien_ban_nghiem_thu_thu_nghiem_khoa.pdf', 1240890, '/storage/innovations/sk-cntt-001/bien_ban.pdf', 'PDF', 'sk-cntt-001')
ON CONFLICT (id) DO UPDATE SET file_name = EXCLUDED.file_name;

-- ------------------------------------------------------------------------------
-- 30. BẢNG CO_INNOVATION (Insert Sequence: 30)
-- ------------------------------------------------------------------------------
INSERT INTO co_innovation (id, innovation_id, user_id, co_innovator_full_name, co_innovator_department_name, contact_info) VALUES
('co-001', 'sk-cntt-001', '1a3592eb-8fbb-40fd-948f-f6e8e3b542f6', 'TS. Nguyễn Văn Giảng', 'Khoa Công nghệ thông tin', 'giangvien@iuh.edu.vn'),
('co-002', 'sk-cntt-001', 'b2222222-2222-2222-2222-222222222222', 'ThS. Trần Thị Thư Ký', 'Khoa Công nghệ thông tin', 'thuky.cntt@iuh.edu.vn')
ON CONFLICT (id) DO UPDATE SET co_innovator_full_name = EXCLUDED.co_innovator_full_name;

-- ------------------------------------------------------------------------------
-- 31. BẢNG COUNCILS (Insert Sequence: 31)
-- ------------------------------------------------------------------------------
INSERT INTO councils (council_id, code, name, finish_at, review_council_level, status, department_id, round_id, created_by, version) VALUES
('council-cntt-001', 'HD-CNTT-2027', 'Hội đồng Thẩm định Sáng kiến Khoa CNTT năm học 2026-2027', '2027-05-30 17:00:00', 'KHOA', 'COMPLETED', '5ae02ed8-5bec-49eb-934f-5a13f7c7eeba', 'round-2026-2027-001', 'admin', 1),
('council-truong-002', 'HD-TRUONG-2027', 'Hội đồng Sáng kiến Cấp Trường ĐHCN TP.HCM năm học 2026-2027', '2027-07-25 17:00:00', 'TRUONG', 'IN_PROGRESS', '99999999-9999-9999-9999-999999999992', 'round-2026-2027-001', 'admin', 1),
('council-qtkd-003', 'HD-QTKD-2027', 'Hội đồng Sáng kiến Khoa Quản trị kinh doanh', '2027-06-15 17:00:00', 'KHOA', 'NEW', '07d76785-ced2-44f0-97f1-6d837d40954e', 'round-2026-2027-001', 'admin', 0),
('council-cancel-004', 'HD-HOAN-2027', 'Hội đồng Tạm dừng đánh giá do hoãn lịch', '2027-06-01 17:00:00', 'KHOA', 'CANCELLED', '53f27a95-9b92-4e29-8cb8-188890944936', 'round-2026-2027-001', 'admin', 0)
ON CONFLICT (council_id) DO UPDATE SET 
    name = EXCLUDED.name,
    status = EXCLUDED.status;

-- ------------------------------------------------------------------------------
-- 32. BẢNG COUNCIL_MEMBER (Insert Sequence: 32)
-- ------------------------------------------------------------------------------
INSERT INTO council_member (council_member_id, council_id, user_id, role) VALUES
-- Hội đồng Khoa CNTT
('cm-cntt-01', 'council-cntt-001', '18545166-b3a5-4ec3-98e4-5858d4127772', 'CHU_TICH'),
('cm-cntt-02', 'council-cntt-001', 'b2222222-2222-2222-2222-222222222222', 'THU_KY'),
('cm-cntt-03', 'council-cntt-001', '436ee4d2-1972-46ce-9b69-8a39caae69be', 'UY_VIEN'),
-- Hội đồng Cấp Trường
('cm-truong-01', 'council-truong-002', 'c1111111-1111-1111-1111-111111111111', 'CHU_TICH'),
('cm-truong-02', 'council-truong-002', '07a8d074-e7cd-4e12-bb7a-05f78f196401', 'THU_KY'),
('cm-truong-03', 'council-truong-002', '436ee4d2-1972-46ce-9b69-8a39caae69be', 'UY_VIEN')
ON CONFLICT (council_member_id) DO UPDATE SET role = EXCLUDED.role;

-- ------------------------------------------------------------------------------
-- 33. BẢNG COUNCIL_INNOVATIONS (Insert Sequence: 33)
-- ------------------------------------------------------------------------------
INSERT INTO council_innovations (id, council_id, innovation_id, assigned_by) VALUES
('ci-001', 'council-cntt-001', 'sk-cntt-001', 'admin'),
('ci-002', 'council-cntt-001', 'sk-cntt-004', 'admin'),
('ci-003', 'council-truong-002', 'sk-cntt-001', 'admin')
ON CONFLICT (council_id, innovation_id) DO NOTHING;

-- ------------------------------------------------------------------------------
-- 34. BẢNG REVIEW_SCORE (Insert Sequence: 34)
-- ------------------------------------------------------------------------------
INSERT INTO review_score (review_score_id, cotent, score_level, actual_score, innovation_id, innovation_decision_id, council_member_id, created_by) VALUES
('rs-001', '{"crit_01": 38, "crit_02": 33, "crit_03": 24, "comment": "Sáng kiến ứng dụng công nghệ hiện đại, có tính thực tiễn rất cao"}'::jsonb, 'XUAT_SAC', 95, 'sk-cntt-001', 'dec-sk-2026-001', 'cm-cntt-01', 'qtv_khoa'),
('rs-002', '{"crit_01": 36, "crit_02": 32, "crit_03": 22, "comment": "Giải pháp giải quyết triệt để bài toán chậm trễ điểm thi"}'::jsonb, 'DAT', 90, 'sk-cntt-001', 'dec-sk-2026-001', 'cm-cntt-02', 'secretary_cntt'),
('rs-003', '{"crit_01": 35, "crit_02": 31, "crit_03": 24, "comment": "Khuyến nghị nhân rộng mô hình ra toàn trường"}'::jsonb, 'DAT', 90, 'sk-cntt-001', 'dec-sk-2026-001', 'cm-cntt-03', 'tv_hoidong')
ON CONFLICT (review_score_id) DO UPDATE SET 
    actual_score = EXCLUDED.actual_score,
    score_level = EXCLUDED.score_level;

-- ------------------------------------------------------------------------------
-- 35. BẢNG REVIEWS & REVIEW_COMMENT (Insert Sequence: 35)
-- ------------------------------------------------------------------------------
INSERT INTO reviews (id, comment, cotent, score_level, council_member_id, innovation_id, created_by) VALUES
('rev-001', 'Đồng ý công nhận sáng kiến cấp cơ sở', '{"summary": "Đạt 91.6 điểm trung bình"}'::jsonb, 'DAT', 'cm-cntt-01', 'sk-cntt-001', 'qtv_khoa')
ON CONFLICT (id) DO UPDATE SET comment = EXCLUDED.comment;

INSERT INTO review_comment (id, comment, review_council_level, council_member_id, innovation_id, created_by) VALUES
('rc-001', 'Giải pháp đã triển khai tại Khoa CNTT từ tháng 1/2027 mang lại phản hồi rất tích cực từ sinh viên và giảng viên.', 'KHOA', 'cm-cntt-01', 'sk-cntt-001', 'qtv_khoa')
ON CONFLICT (id) DO UPDATE SET comment = EXCLUDED.comment;

-- ------------------------------------------------------------------------------
-- 36. BẢNG REPORTS & REPORT_INNOVATION_DETAIL (Insert Sequence: 36)
-- ------------------------------------------------------------------------------
INSERT INTO reports (id, applicable_year, generated_pd_path, meeting_details, report_type, created_by) VALUES
('rep-001', 2027, '/storage/reports/2027/Tong_Hop_Sang_Kien_Khoa_CNTT.pdf', 'Họp Hội đồng sáng kiến Khoa CNTT ngày 25/05/2027', 'INNOVATION', 'admin')
ON CONFLICT (id) DO UPDATE SET applicable_year = EXCLUDED.applicable_year;

INSERT INTO report_innovation_detail (id, display_order, innovation_id, report_id, data_fields) VALUES
('rid-001', 1, 'sk-cntt-001', 'rep-001', '{"score": 91.6, "result": "DAT", "author": "TS. Nguyễn Văn Giảng"}'::jsonb)
ON CONFLICT (id) DO UPDATE SET display_order = EXCLUDED.display_order;

-- ------------------------------------------------------------------------------
-- 37. BẢNG GENERATED_DOCUMENTS (Insert Sequence: 37)
-- ------------------------------------------------------------------------------
INSERT INTO generated_documents (generated_document_id, generated_file_name, docx_file_path, pdf_file_path, original_template_name, file_size, generated_by, form_template_id, innovation_id) VALUES
('gdoc-001', 'Giay_Chung_Nhan_Sang_Kien_sk_cntt_001.pdf', '/storage/docs/sk-001.docx', '/storage/certificates/sk-cntt-001.pdf', 'Mau_01_SK_CS.docx', 256100, 'admin', 'tmpl-sk-001', 'sk-cntt-001')
ON CONFLICT (generated_document_id) DO UPDATE SET generated_file_name = EXCLUDED.generated_file_name;

-- ------------------------------------------------------------------------------
-- 38. BẢNG USER_SIGNATURE_PROFILE & DIGITAL_SIGNATURE (Insert Sequence: 38)
-- ------------------------------------------------------------------------------
INSERT INTO user_signature_profile (user_signature_profile_id, user_id, certificate_issuer, certificate_serial, certificate_valid_from, certificate_valid_to, path_url, public_key) VALUES
('sig-prof-dean-001', '18545166-b3a5-4ec3-98e4-5858d4127772', 'VNPT-CA / Ban Cơ yếu Chính phủ', '7702-8819-AABB-CCDD', '2025-01-01 00:00:00', '2028-01-01 23:59:59', '/signatures/dean_cntt_cert.png', 'MIIBIjANBgkqhkiG9w0BAQEFAAOCAQ8AMIIBCgKCAQEA0w...')
ON CONFLICT (user_signature_profile_id) DO UPDATE SET certificate_serial = EXCLUDED.certificate_serial;

INSERT INTO digital_signature (digital_signature_id, user_id, user_signature_profile_id, document_hash, signature_hash, signature_status, sign_at, document_type, signed_as_role) VALUES
('dig-sig-001', '18545166-b3a5-4ec3-98e4-5858d4127772', 'sig-prof-dean-001', 
 'sha256:e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855', 
 'RSA:PKCS1v15:sig_hash_89a0fbc921980...', 
 'SIGNED', '2027-07-19 14:00:00', 1, 1)
ON CONFLICT (digital_signature_id) DO UPDATE SET signature_status = EXCLUDED.signature_status;

-- ------------------------------------------------------------------------------
-- 39. BẢNG INNOVATION-PHASE (Insert Sequence: 39)
-- ------------------------------------------------------------------------------
INSERT INTO "innovation-phase" (innovation_phase_id, name, phase_type, phase_order, start_date, end_date, allow_late_submission, is_deadline, review_council_level, innovation_round_id) VALUES
('phase-01', 'Giai đoạn 1: Tiếp nhận hồ sơ sáng kiến trực tuyến', 'SUBMISSION', 1, '2026-09-01 00:00:00', '2027-04-30 23:59:59', false, true, 'KHOA', 'round-2026-2027-001'),
('phase-02', 'Giai đoạn 2: Hội đồng cấp Khoa thẩm định và chấm điểm', 'SCORING', 2, '2027-05-01 00:00:00', '2027-05-31 23:59:59', false, true, 'KHOA', 'round-2026-2027-001'),
('phase-03', 'Giai đoạn 3: Hội đồng cấp Trường thẩm định và công nhận', 'ANNOUNCEMENT', 3, '2027-06-01 00:00:00', '2027-06-30 23:59:59', false, true, 'TRUONG', 'round-2026-2027-001')
ON CONFLICT (innovation_phase_id) DO UPDATE SET name = EXCLUDED.name;

COMMIT;
