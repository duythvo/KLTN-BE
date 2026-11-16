-- REVIEWED was never a decision: return legacy values to the corresponding review queue.
DO $$
DECLARE status_check RECORD;
BEGIN
    FOR status_check IN
        SELECT c.conname FROM pg_constraint c
        WHERE c.conrelid = 'innovations'::regclass AND c.contype = 'c'
          AND cardinality(c.conkey) = 1
          AND (SELECT attnum FROM pg_attribute
               WHERE attrelid = c.conrelid AND attname = 'status') = ANY(c.conkey)
    LOOP
        EXECUTE format('ALTER TABLE innovations DROP CONSTRAINT %I', status_check.conname);
    END LOOP;
END $$;

UPDATE innovations SET status = CASE status
    WHEN 'KHOA_REVIEWED' THEN 'PENDING_KHOA_REVIEW'
    WHEN 'TRUONG_REVIEWED' THEN 'PENDING_TRUONG_REVIEW'
END
WHERE status IN ('KHOA_REVIEWED', 'TRUONG_REVIEWED');

ALTER TABLE innovations ADD CONSTRAINT ck_innovation_status_v3 CHECK (status IN (
    'DRAFT', 'SUBMITTED', 'PENDING_KHOA_REVIEW', 'KHOA_APPROVED', 'KHOA_REJECTED',
    'PENDING_TRUONG_REVIEW', 'TRUONG_APPROVED', 'TRUONG_REJECTED', 'FINAL_APPROVED'
));
