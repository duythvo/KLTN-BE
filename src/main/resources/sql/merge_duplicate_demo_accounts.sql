-- =============================================================================================
-- Gộp tài khoản demo bị trùng người (chạy tay, KHÔNG phải migration Flyway).
--
-- AdminUserInitializer (trước 2026-11-20) tạo 2 tài khoản cho cùng một người demo:
--   01003001 → giangvien   (TS. Nguyễn Văn Giảng)
--   01002001 → qtv_khoa    (TS. Lê Quản Trị Khoa)
--   01004001 → tv_hoidong  (PGS.TS. Trần Thị Hội Đồng)
-- khiến danh sách "Duyệt hồ sơ tự đánh giá" hiện 2 dòng cho một người. Script chuyển dữ liệu của tài khoản
-- phụ (a) sang tài khoản chính (m), bỏ bản trùng, rồi xóa tài khoản phụ.
--
-- Quy tắc: trùng thì giữ bản của tài khoản chính; không trùng thì chuyển sang tài khoản chính.
-- Chạy trong MỘT transaction; còn sót tham chiếu nào tới tài khoản phụ thì lệnh xóa user cuối cùng lỗi → rollback.
-- Mỗi khối bắt đầu bằng dòng "-- @@ <nhãn>" (runner dùng để in số dòng bị ảnh hưởng từng bước).
-- =============================================================================================

-- @@ Cặp tài khoản cần gộp
CREATE TEMP TABLE acct_merge ON COMMIT DROP AS
SELECT a.user_id AS a, m.user_id AS m, a.personal_id AS apid, m.personal_id AS mpid
FROM users a
JOIN users m ON (a.personal_id, m.personal_id) IN (('01003001', 'giangvien'), ('01002001', 'qtv_khoa'), ('01004001', 'tv_hoidong'));

-- @@ Vai trò: hợp nhất vào tài khoản chính
INSERT INTO user_roles (user_id, role_name)
SELECT DISTINCT p.m, ur.role_name FROM user_roles ur JOIN acct_merge p ON ur.user_id = p.a
WHERE NOT EXISTS (SELECT 1 FROM user_roles x WHERE x.user_id = p.m AND x.role_name = ur.role_name);

-- @@ Vai trò: xóa của tài khoản phụ
DELETE FROM user_roles ur USING acct_merge p WHERE ur.user_id = p.a;

-- @@ Điểm tháng: xóa tháng tài khoản chính đã có
DELETE FROM ees_monthly_ratings r USING acct_merge p
WHERE r.user_id = p.a AND EXISTS (SELECT 1 FROM ees_monthly_ratings x WHERE x.user_id = p.m
      AND x.period_id IS NOT DISTINCT FROM r.period_id AND x.year = r.year AND x.month = r.month);

-- @@ Điểm tháng: chuyển phần còn lại sang tài khoản chính
UPDATE ees_monthly_ratings r SET user_id = p.m FROM acct_merge p WHERE r.user_id = p.a;

-- @@ Lịch sử thi đua hợp nhất: xóa bản trùng
DELETE FROM ees_achievement_history h USING acct_merge p
WHERE h.user_id = p.a AND EXISTS (SELECT 1 FROM ees_achievement_history x WHERE x.user_id = p.m
      AND x.academic_year = h.academic_year AND x.kind = h.kind AND coalesce(x.code, '') = coalesce(h.code, ''));

-- @@ Lịch sử thi đua hợp nhất: chuyển phần còn lại
UPDATE ees_achievement_history h SET user_id = p.m FROM acct_merge p WHERE h.user_id = p.a;

-- @@ Hồ sơ tự đánh giá trùng đợt (giữ hồ sơ của tài khoản chính)
CREATE TEMP TABLE drop_eval ON COMMIT DROP AS
SELECT e.id FROM ees_personal_evaluations e JOIN acct_merge p ON e.user_id = p.a
WHERE EXISTS (SELECT 1 FROM ees_personal_evaluations x WHERE x.user_id = p.m AND x.period_id = e.period_id);

-- @@ Phiếu bầu cho ứng viên là hồ sơ trùng
DELETE FROM ees_ballots b USING ees_vote_candidates vc
WHERE b.candidate_id = vc.id AND vc.evaluation_id IN (SELECT id FROM drop_eval);

-- @@ Ứng viên bỏ phiếu là hồ sơ trùng
DELETE FROM ees_vote_candidates WHERE evaluation_id IN (SELECT id FROM drop_eval);

-- @@ Chuyển giá trị mẫu còn thiếu sang hồ sơ của tài khoản chính
WITH missing_submissions AS (
    SELECT DISTINCT ON (s.form_id, main_eval.id) s.id, main_eval.id AS target_id
    FROM ees_form_submissions s
    JOIN ees_personal_evaluations duplicate_eval ON duplicate_eval.id = s.personal_evaluation_id
    JOIN acct_merge p ON p.a = duplicate_eval.user_id
    JOIN ees_personal_evaluations main_eval ON main_eval.user_id = p.m AND main_eval.period_id = duplicate_eval.period_id
    WHERE NOT EXISTS (
        SELECT 1 FROM ees_form_submissions existing
        WHERE existing.form_id = s.form_id AND existing.personal_evaluation_id = main_eval.id
    )
    ORDER BY s.form_id, main_eval.id, s.updated_at DESC, s.id
)
UPDATE ees_form_submissions s SET personal_evaluation_id = m.target_id
FROM missing_submissions m WHERE s.id = m.id;

-- @@ Xóa hồ sơ trùng
DELETE FROM ees_personal_evaluations WHERE id IN (SELECT id FROM drop_eval);

-- @@ Hồ sơ không trùng đợt: chuyển sang tài khoản chính
UPDATE ees_personal_evaluations e SET user_id = p.m FROM acct_merge p WHERE e.user_id = p.a;

-- @@ Đề cử thi đua: xóa bản trùng
DELETE FROM ees_emulation_nominations n USING acct_merge p
WHERE n.user_id = p.a AND EXISTS (SELECT 1 FROM ees_emulation_nominations x WHERE x.dossier_id = n.dossier_id
      AND x.user_id = p.m AND x.award_title = n.award_title);

-- @@ Đề cử thi đua: chuyển phần còn lại
UPDATE ees_emulation_nominations n SET user_id = p.m FROM acct_merge p WHERE n.user_id = p.a;

-- @@ Bỏ phiếu: mã ứng viên / phiếu còn lại theo mã nhân sự
UPDATE ees_vote_candidates vc SET nominee_id = p.mpid FROM acct_merge p WHERE vc.nominee_id = p.apid;
UPDATE ees_ballots b SET nominee_id = p.mpid FROM acct_merge p WHERE b.nominee_id = p.apid;

-- @@ Bỏ phiếu: lượt tham gia (trùng phiên thì xóa)
DELETE FROM ees_vote_participations vp USING acct_merge p
WHERE vp.voter_id = p.apid AND EXISTS (SELECT 1 FROM ees_vote_participations x WHERE x.session_id = vp.session_id AND x.voter_id = p.mpid);
UPDATE ees_vote_participations vp SET voter_id = p.mpid FROM acct_merge p WHERE vp.voter_id = p.apid;

-- @@ Hội đồng sáng kiến: điểm chấm trùng (tài khoản chính đã chấm cùng sáng kiến trong cùng hội đồng)
DELETE FROM review_score rs USING council_member cm, acct_merge p
WHERE rs.council_member_id = cm.council_member_id AND cm.user_id = p.a
  AND EXISTS (SELECT 1 FROM review_score x JOIN council_member cx ON cx.council_member_id = x.council_member_id
              WHERE cx.user_id = p.m AND cx.council_id = cm.council_id AND x.innovation_id = rs.innovation_id);

-- @@ Hội đồng sáng kiến: chuyển điểm / nhận xét còn lại sang thành viên chính cùng hội đồng
UPDATE review_score rs SET council_member_id = cx.council_member_id
FROM council_member cm JOIN acct_merge p ON cm.user_id = p.a
JOIN council_member cx ON cx.user_id = p.m AND cx.council_id = cm.council_id
WHERE rs.council_member_id = cm.council_member_id;
UPDATE review_comment rc SET council_member_id = cx.council_member_id
FROM council_member cm JOIN acct_merge p ON cm.user_id = p.a
JOIN council_member cx ON cx.user_id = p.m AND cx.council_id = cm.council_id
WHERE rc.council_member_id = cm.council_member_id;
UPDATE reviews r SET council_member_id = cx.council_member_id
FROM council_member cm JOIN acct_merge p ON cm.user_id = p.a
JOIN council_member cx ON cx.user_id = p.m AND cx.council_id = cm.council_id
WHERE r.council_member_id = cm.council_member_id;

-- @@ Hội đồng sáng kiến: bỏ thành viên trùng, chuyển phần còn lại
DELETE FROM council_member cm USING acct_merge p
WHERE cm.user_id = p.a AND EXISTS (SELECT 1 FROM council_member x WHERE x.user_id = p.m AND x.council_id = cm.council_id);
UPDATE council_member cm SET user_id = p.m FROM acct_merge p WHERE cm.user_id = p.a;

-- @@ Mọi cột user id còn lại (khóa ngoại tới users hoặc tên *user_id) và cột audit theo mã nhân sự
DO $$
DECLARE r record;
BEGIN
  FOR r IN
    SELECT DISTINCT c.table_name, c.column_name, 'id' AS kind
    FROM information_schema.columns c
    WHERE c.table_schema = 'public' AND c.table_name <> 'users' AND c.data_type IN ('character varying', 'text')
      AND (c.column_name ~ '(^|_)user_id$'
           OR EXISTS (SELECT 1 FROM information_schema.key_column_usage k
                      JOIN information_schema.constraint_column_usage u ON u.constraint_name = k.constraint_name
                      JOIN information_schema.table_constraints t ON t.constraint_name = k.constraint_name AND t.constraint_type = 'FOREIGN KEY'
                      WHERE k.table_name = c.table_name AND k.column_name = c.column_name AND u.table_name = 'users'))
    UNION
    SELECT c.table_name, c.column_name, 'pid'
    FROM information_schema.columns c
    WHERE c.table_schema = 'public' AND c.table_name <> 'users' AND c.data_type IN ('character varying', 'text')
      AND c.column_name IN ('created_by', 'updated_by', 'approved_by', 'submitted_by', 'reviewed_by', 'voter_id', 'nominee_id')
  LOOP
    IF r.kind = 'id' THEN
      EXECUTE format('UPDATE %I t SET %I = p.m FROM acct_merge p WHERE t.%I = p.a', r.table_name, r.column_name, r.column_name);
    ELSE
      EXECUTE format('UPDATE %I t SET %I = p.mpid FROM acct_merge p WHERE t.%I = p.apid', r.table_name, r.column_name, r.column_name);
    END IF;
  END LOOP;
END $$;

-- @@ Xóa tài khoản phụ (lỗi nếu còn tham chiếu → rollback toàn bộ)
DELETE FROM users u USING acct_merge p WHERE u.user_id = p.a;
