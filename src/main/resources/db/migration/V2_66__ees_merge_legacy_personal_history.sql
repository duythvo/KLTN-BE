DO $$
BEGIN
    IF to_regclass('ees_personal_history') IS NULL THEN
        RETURN;
    END IF;

    IF EXISTS (
        SELECT 1
        FROM ees_personal_history old
        JOIN ees_achievement_history current ON current.id = old.id
        WHERE ROW(current.subject_type, current.user_id, current.kind, current.academic_year,
                  current.content, current.decision_number)
              IS DISTINCT FROM
              ROW('PERSON', old.user_id, old.kind, old.academic_year, old.content, old.decision_number)
    ) THEN
        RAISE EXCEPTION 'Conflicting IDs in legacy EES personal history. Reconcile them before migration.';
    END IF;

    INSERT INTO ees_achievement_history (
        id, user_id, kind, academic_year, content, decision_number, created_at, updated_at,
        subject_type, source, status, code
    )
    SELECT old.id, old.user_id, old.kind, old.academic_year, old.content, old.decision_number,
           old.created_at, old.updated_at, 'PERSON', 'SELF_DECLARED', 'PENDING',
           CASE
               WHEN old.kind = 'RATING' AND old.content ILIKE '%xuất sắc%' THEN 'HOAN_THANH_XUAT_SAC_NHIEM_VU'
               WHEN old.kind = 'RATING' AND old.content ILIKE '%không hoàn thành%' THEN 'KHONG_HOAN_THANH_NHIEM_VU'
               WHEN old.kind = 'RATING' AND old.content ILIKE '%tốt%' THEN 'HOAN_THANH_TOT_NHIEM_VU'
               WHEN old.kind = 'RATING' AND old.content ILIKE '%hoàn thành nhiệm vụ%' THEN 'HOAN_THANH_NHIEM_VU'
               WHEN old.kind = 'TITLE' AND old.content ILIKE '%toàn quốc%' THEN 'CHIEN_SI_THI_DUA_TOAN_QUOC'
               WHEN old.kind = 'TITLE' AND (old.content ILIKE '%cấp bộ%' OR old.content ILIKE '%thi đua bộ%') THEN 'CHIEN_SI_THI_DUA_BO'
               WHEN old.kind = 'TITLE' AND (old.content ILIKE '%cơ sở%' OR old.content ILIKE '%CSTĐCS%') THEN 'CHIEN_SI_THI_DUA_CO_SO'
               WHEN old.kind = 'TITLE' AND old.content ILIKE '%tiên tiến%' THEN 'LAO_DONG_TIEN_TIEN'
               WHEN old.kind = 'AWARD' AND old.content ILIKE '%thủ tướng%' THEN 'BANG_KHEN_THU_TUONG'
               WHEN old.kind = 'AWARD' AND old.content ILIKE '%bằng khen%' THEN 'BANG_KHEN_BO'
               WHEN old.kind = 'AWARD' AND old.content ILIKE '%giấy khen%' THEN 'GIAY_KHEN_HIEU_TRUONG'
               WHEN old.kind = 'AWARD' AND old.content ILIKE '%huân chương%' THEN 'HUAN_CHUONG_LAO_DONG'
               WHEN old.kind = 'AWARD' AND old.content ILIKE '%kỷ niệm chương%' THEN 'KY_NIEM_CHUONG'
               ELSE 'OTHER'
           END
    FROM ees_personal_history old
    WHERE NOT EXISTS (SELECT 1 FROM ees_achievement_history current WHERE current.id = old.id);
END $$;
