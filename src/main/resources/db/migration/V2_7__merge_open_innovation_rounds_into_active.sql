-- OPEN and ACTIVE had identical operation windows. Preserve existing active rounds.
UPDATE innovation_rounds SET innovation_round_status = 'ACTIVE'
WHERE innovation_round_status = 'OPEN';

ALTER TABLE innovation_rounds ALTER COLUMN innovation_round_status SET DEFAULT 'DRAFT';

ALTER TABLE innovation_rounds ADD CONSTRAINT ck_innovation_round_status
CHECK (innovation_round_status IN ('DRAFT', 'ACTIVE', 'INACTIVE', 'COMPLETED', 'CANCELLED'));
