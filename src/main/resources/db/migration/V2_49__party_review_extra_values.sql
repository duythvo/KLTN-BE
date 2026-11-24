-- Phương án A: biến mới của mẫu Mẫu 03 (form chi bộ sinh theo mẫu).
ALTER TABLE ees_party_cell_reviews ADD COLUMN IF NOT EXISTS extra_values_json TEXT;
