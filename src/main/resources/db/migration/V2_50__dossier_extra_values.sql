-- Phương án A: biến mới của các mẫu đơn vị (Mẫu 1, 2, 4, 5, 07) — đơn vị nhập ở "Thông tin bổ sung"; {mã mẫu: {biến: giá trị}}.
ALTER TABLE ees_emulation_dossiers ADD COLUMN IF NOT EXISTS extra_values_json TEXT;
