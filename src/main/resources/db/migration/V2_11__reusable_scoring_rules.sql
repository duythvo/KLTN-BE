ALTER TABLE innovation_decision ADD COLUMN IF NOT EXISTS passing_score integer NOT NULL DEFAULT 80;
ALTER TABLE innovation_decision ADD COLUMN IF NOT EXISTS library_template boolean NOT NULL DEFAULT false;
ALTER TABLE innovation_decision ADD COLUMN IF NOT EXISTS default_rule boolean NOT NULL DEFAULT false;
ALTER TABLE innovation_decision ADD COLUMN IF NOT EXISTS archived boolean NOT NULL DEFAULT false;
ALTER TABLE innovation_decision ADD COLUMN IF NOT EXISTS source_decision_id varchar(255);
ALTER TABLE scoring_criteria ADD COLUMN IF NOT EXISTS scoring_mode varchar(16) DEFAULT 'SUM';
ALTER TABLE scoring_criteria ADD COLUMN IF NOT EXISTS sort_order integer DEFAULT 0;
ALTER TABLE sub_criteria ADD COLUMN IF NOT EXISTS sort_order integer DEFAULT 0;
CREATE UNIQUE INDEX IF NOT EXISTS uk_scoring_rule_default ON innovation_decision (default_rule) WHERE library_template AND default_rule;
CREATE INDEX IF NOT EXISTS idx_scoring_rule_source ON innovation_decision (source_decision_id);
ALTER TABLE innovation_decision ADD CONSTRAINT ck_scoring_passing_score CHECK(passing_score BETWEEN 1 AND 100);
ALTER TABLE innovation_decision ADD CONSTRAINT ck_scoring_library_flags CHECK(NOT default_rule OR (library_template AND NOT archived));
ALTER TABLE innovation_decision ADD CONSTRAINT fk_scoring_rule_source FOREIGN KEY(source_decision_id) REFERENCES innovation_decision(innovation_decision_id);
ALTER TABLE scoring_criteria ADD CONSTRAINT ck_scoring_mode CHECK(scoring_mode IN ('SUM','LEVEL'));
-- Only the verified historical 142 definition uses alternative levels.
UPDATE scoring_criteria SET scoring_mode='LEVEL',sort_order=CASE name WHEN 'Tính mới của sáng kiến' THEN 0 WHEN 'Tính khả thi của sáng kiến' THEN 1 ELSE 2 END
WHERE innovation_decision_id='3ab0df99-0160-470e-be8f-aadb02680a01';
