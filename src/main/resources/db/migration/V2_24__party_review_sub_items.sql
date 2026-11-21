-- Mẫu 03: mục 1.1 của mẫu gốc có 4 mục con — lưu riêng từng mục.
-- political_moral_assessment giữ lại (bản ghép 4 mục) cho các trang đang hiển thị nó.
ALTER TABLE ees_party_cell_reviews ADD COLUMN IF NOT EXISTS political_ideology TEXT;
ALTER TABLE ees_party_cell_reviews ADD COLUMN IF NOT EXISTS ethics_lifestyle TEXT;
ALTER TABLE ees_party_cell_reviews ADD COLUMN IF NOT EXISTS discipline_awareness TEXT;
ALTER TABLE ees_party_cell_reviews ADD COLUMN IF NOT EXISTS work_style TEXT;
