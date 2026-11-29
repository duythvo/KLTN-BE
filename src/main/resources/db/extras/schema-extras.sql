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

-- Foreign keys with ON DELETE as in the dev database (deleting a vote session removes its ballots, …).
-- Hibernate creates these without ON DELETE (or not at all), so a delete that works in dev would fail here.
DO $$
DECLARE
    fk RECORD;
    old TEXT;
BEGIN
    FOR fk IN SELECT * FROM (VALUES
        ('ees_ballots', 'candidate_id', 'ees_ballots_candidate_id_fkey', 'ees_vote_candidates(id) ON DELETE CASCADE'),
        ('ees_ballots', 'session_id', 'ees_ballots_session_id_fkey', 'ees_vote_sessions(id) ON DELETE CASCADE'),
        ('ees_vote_candidates', 'session_id', 'ees_vote_candidates_session_id_fkey', 'ees_vote_sessions(id) ON DELETE CASCADE'),
        ('ees_vote_participations', 'session_id', 'ees_vote_participations_session_id_fkey', 'ees_vote_sessions(id) ON DELETE CASCADE')
    ) AS t(tbl, col, name, target)
    LOOP
        IF EXISTS (SELECT 1 FROM pg_constraint WHERE conname = fk.name) THEN CONTINUE; END IF;
        -- drop the Hibernate foreign key on the same column, if any
        FOR old IN SELECT c.conname FROM pg_constraint c
                   JOIN pg_attribute a ON a.attrelid = c.conrelid AND a.attnum = ANY (c.conkey)
                   WHERE c.contype = 'f' AND c.conrelid = fk.tbl::regclass AND a.attname = fk.col AND array_length(c.conkey, 1) = 1
        LOOP
            EXECUTE format('ALTER TABLE %I DROP CONSTRAINT %I', fk.tbl, old);
        END LOOP;
        EXECUTE format('ALTER TABLE %I ADD CONSTRAINT %I FOREIGN KEY (%I) REFERENCES %s', fk.tbl, fk.name, fk.col, fk.target);
    END LOOP;
END $$;

-- one department per code (the backend looks departments up by code)
CREATE UNIQUE INDEX IF NOT EXISTS uk_departments_code ON departments (department_code);
