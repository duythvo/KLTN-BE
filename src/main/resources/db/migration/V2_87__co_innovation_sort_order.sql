-- Thứ tự đồng tác giả theo lúc nhập: bảng tác giả trong Mẫu 2 in đúng thứ tự (trước đây xếp theo UUID → ngẫu nhiên).
-- Dữ liệu cũ để NULL (xếp sau, theo id) — thứ tự được ghi lại ở lần lưu sáng kiến kế tiếp.
ALTER TABLE co_innovation ADD COLUMN IF NOT EXISTS sort_order integer;
