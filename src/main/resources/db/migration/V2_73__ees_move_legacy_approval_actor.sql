LOCK TABLE ees_personal_evaluations IN ACCESS EXCLUSIVE MODE;

INSERT INTO ees_evaluation_action_logs (id, evaluation_id, action, actor_personal_id, actor_name, note, created_at)
SELECT gen_random_uuid()::text, e.id, 'APPROVED', e.approved_by, u.full_name,
       'Thông tin duyệt từ hồ sơ cũ', coalesce(e.approved_at, e.updated_at, e.created_at)
FROM ees_personal_evaluations e
LEFT JOIN users u ON u.personal_id = e.approved_by
WHERE e.approved_by IS NOT NULL AND btrim(e.approved_by) <> ''
  AND NOT EXISTS (
    SELECT 1 FROM ees_evaluation_action_logs log
    WHERE log.evaluation_id = e.id AND log.action = 'APPROVED' AND log.actor_personal_id = e.approved_by
      AND (e.approved_at IS NULL OR log.created_at >= e.approved_at)
  );

ALTER TABLE ees_personal_evaluations DROP COLUMN approved_by;
