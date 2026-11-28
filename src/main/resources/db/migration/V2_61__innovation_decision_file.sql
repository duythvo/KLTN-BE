-- File PDF quyết định đính kèm (thư viện quyết định & bản sao của từng đợt)
ALTER TABLE innovation_decision ADD COLUMN IF NOT EXISTS decision_file_path varchar(512);
ALTER TABLE innovation_decision ADD COLUMN IF NOT EXISTS decision_file_name varchar(255);
