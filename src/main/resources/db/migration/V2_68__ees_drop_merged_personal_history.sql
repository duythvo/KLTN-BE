DO $$
BEGIN
    IF to_regclass('ees_personal_history') IS NULL THEN
        RETURN;
    END IF;

    IF EXISTS (
        SELECT 1
        FROM ees_personal_history old
        LEFT JOIN ees_achievement_history current ON current.id = old.id
        WHERE current.id IS NULL
           OR ROW(current.subject_type, current.user_id, current.kind, current.academic_year,
                  current.content, current.decision_number)
              IS DISTINCT FROM
              ROW('PERSON', old.user_id, old.kind, old.academic_year, old.content, old.decision_number)
    ) THEN
        RAISE EXCEPTION 'Legacy EES personal history still contains unmatched rows.';
    END IF;

    DROP TABLE ees_personal_history;
END $$;
