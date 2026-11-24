-- deploy_v6: giá trị "Thông tin bổ sung" (ô nhập tự sinh từ biến của mẫu V3 mà hệ thống không có dữ liệu), theo tên biến.
ALTER TABLE ees_personal_evaluations ADD COLUMN IF NOT EXISTS extra_values_json TEXT;
