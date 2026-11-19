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
CREATE INDEX IF NOT EXISTS idx_historical_awards_year ON ees_historical_awards (academic_year);
CREATE INDEX IF NOT EXISTS idx_historical_awards_type ON ees_historical_awards (award_type);
CREATE INDEX IF NOT EXISTS idx_historical_awards_personal_id ON ees_historical_awards (personal_id);
CREATE INDEX IF NOT EXISTS idx_historical_awards_user_id ON ees_historical_awards (user_id);
CREATE INDEX IF NOT EXISTS idx_service_periods_dates ON ees_service_periods (start_date, end_date);
CREATE INDEX IF NOT EXISTS idx_service_periods_personal_id ON ees_service_periods (personal_id);
CREATE INDEX IF NOT EXISTS idx_service_periods_user_id ON ees_service_periods (user_id);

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
        ('ees_council_reviews', 'department_id', 'ees_council_reviews_department_id_fkey', 'departments(department_id) ON DELETE CASCADE'),
        ('ees_council_reviews', 'dossier_id', 'ees_council_reviews_dossier_id_fkey', 'ees_emulation_dossiers(id) ON DELETE CASCADE'),
        ('ees_council_reviews', 'period_id', 'ees_council_reviews_period_id_fkey', 'ees_evaluation_periods(id) ON DELETE CASCADE'),
        ('ees_emulation_decisions', 'period_id', 'ees_emulation_decisions_period_id_fkey', 'ees_evaluation_periods(id) ON DELETE CASCADE'),
        ('ees_paper_ballot_results', 'department_id', 'ees_paper_ballot_results_department_id_fkey', 'departments(department_id) ON DELETE SET NULL'),
        ('ees_paper_ballot_results', 'nomination_id', 'ees_paper_ballot_results_nomination_id_fkey', 'ees_emulation_nominations(id) ON DELETE CASCADE'),
        ('ees_paper_ballot_results', 'period_id', 'ees_paper_ballot_results_period_id_fkey', 'ees_evaluation_periods(id) ON DELETE CASCADE'),
        ('ees_paper_ballot_results', 'user_id', 'ees_paper_ballot_results_user_id_fkey', 'users(user_id) ON DELETE SET NULL'),
        ('ees_vote_candidates', 'session_id', 'ees_vote_candidates_session_id_fkey', 'ees_vote_sessions(id) ON DELETE CASCADE'),
        ('ees_vote_participations', 'session_id', 'ees_vote_participations_session_id_fkey', 'ees_vote_sessions(id) ON DELETE CASCADE'),
        ('users', 'party_cell_id', 'fk_users_party_cell', 'ees_party_cells(id) ON DELETE SET NULL')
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
