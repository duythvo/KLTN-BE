-- Lô điểm tháng: thư ký nạp → Nháp (kiểm tra, xác nhận tháng trống) → Gửi TC-HC.
-- file_user_ids: mọi cán bộ có dòng trong tệp (kể cả để trống hết các tháng) — ô trống = tháng không được đánh giá.
-- missing_confirmations: người có tháng trống đã được xác nhận "đúng, không được đánh giá" (ai, lúc nào).
ALTER TABLE ees_monthly_rating_batches ADD COLUMN IF NOT EXISTS file_user_ids TEXT;
ALTER TABLE ees_monthly_rating_batches ADD COLUMN IF NOT EXISTS missing_confirmations TEXT;
