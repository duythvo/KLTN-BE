-- Bộ hồ sơ đã nộp được lưu thành file (Mẫu 7, từng người 01/02, 03, 6): mã tài liệu -> object key. Lưu một lần, không ghi đè.
ALTER TABLE ees_emulation_dossiers ADD COLUMN IF NOT EXISTS archived_files_json TEXT;
