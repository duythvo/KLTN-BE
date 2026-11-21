-- Mẫu 03 gốc không có "đề xuất xếp loại": chi bộ không còn nhập mục này.
-- Giữ cột (không xóa dữ liệu cũ), chỉ bỏ ràng buộc bắt buộc.
ALTER TABLE ees_party_cell_reviews ALTER COLUMN suggested_rating DROP NOT NULL;
