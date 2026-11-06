-- ==============================================================================
-- Migration V2_3: Hỗ trợ bộ 5 file hồ sơ nộp cấp Trường & Số hóa Báo cáo thành tích tập thể (Mẫu 04/05)
-- 1. Thêm scanned_collective_report_url (Báo cáo thành tích tập thể Mẫu 04/05)
-- 2. Thêm scanned_individual_minutes_url (Biên bản họp đánh giá cá nhân Mẫu 05)
-- 3. Thêm scanned_summary_list_url (Bảng tổng hợp danh sách đề xuất Mẫu 03)
-- 4. Thêm collective_report_json (Dữ liệu số hóa báo cáo thành tích & lịch sử thi đua tập thể)
-- ==============================================================================

ALTER TABLE ees_emulation_dossiers
ADD COLUMN IF NOT EXISTS scanned_collective_report_url VARCHAR(512),
ADD COLUMN IF NOT EXISTS scanned_individual_minutes_url VARCHAR(512),
ADD COLUMN IF NOT EXISTS scanned_summary_list_url VARCHAR(512),
ADD COLUMN IF NOT EXISTS collective_report_json TEXT;

