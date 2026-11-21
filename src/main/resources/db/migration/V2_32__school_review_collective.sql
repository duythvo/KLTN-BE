-- PHASE-15 ①b: Nhà trường chấm lại Mẫu 07 (cột Ban Giám hiệu + ghi chú) và chốt danh hiệu tập thể
ALTER TABLE ees_unit_evaluations ADD COLUMN IF NOT EXISTS school_criteria_json TEXT;
ALTER TABLE ees_emulation_dossiers ADD COLUMN IF NOT EXISTS school_collective_title VARCHAR(40);
ALTER TABLE ees_emulation_dossiers ADD COLUMN IF NOT EXISTS school_collective_note TEXT;
