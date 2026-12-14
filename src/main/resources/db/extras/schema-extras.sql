-- Constraints and indexes the dev database has (from the Flyway files in KLTN-BE/src/main/resources/db/migration)
-- that Hibernate does not create on a new, empty database. Run by DatabaseConstraintMigrator on every start, after Hibernate created the tables
-- Idempotent.

-- one chair (CHU_TICH) and one secretary (THU_KY) per council
CREATE UNIQUE INDEX IF NOT EXISTS uk_council_member_single_leader
    ON council_member (council_id, role) WHERE role IN ('CHU_TICH', 'THU_KY');

-- a council cannot end before it starts
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'ck_council_schedule_order') THEN
        ALTER TABLE councils ADD CONSTRAINT ck_council_schedule_order
            CHECK (start_date IS NULL OR end_date IS NULL OR start_date <= end_date);
    END IF;
END $$;

-- query speed
CREATE INDEX IF NOT EXISTS idx_council_round_status ON councils (round_id, status);

-- one department per code (the backend looks departments up by code)
CREATE UNIQUE INDEX IF NOT EXISTS uk_departments_code ON departments (department_code);
