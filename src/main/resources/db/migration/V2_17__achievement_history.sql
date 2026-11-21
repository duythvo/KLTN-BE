-- PHASE-09 / Giai đoạn 1b: Lịch sử thi đua hợp nhất (cá nhân + đơn vị).
-- Nâng cấp ees_personal_history (V2_14) thành ees_achievement_history, giữ nguyên dữ liệu đã nhập.
-- Phục vụ Mẫu số 6 (Báo cáo thành tích CSTĐCS): mục II.3 Quyết định đánh giá viên chức, mục III Danh hiệu thi đua
-- và Hình thức khen thưởng — mỗi dòng cần Năm, Nội dung, Số + ngày quyết định, Cơ quan ban hành.

-- Đổi tên khi bảng mới chưa có. DB đã được Hibernate (ddl-auto) tạo sẵn ees_achievement_history thì giữ nguyên;
-- bảng cũ ees_personal_history để nguyên (không xóa dữ liệu).
DO $$
BEGIN
  IF to_regclass('ees_achievement_history') IS NULL THEN
    ALTER TABLE IF EXISTS ees_personal_history RENAME TO ees_achievement_history;
    ALTER INDEX IF EXISTS idx_personal_history_user RENAME TO idx_achievement_history_user;
  END IF;
END $$;

ALTER TABLE ees_achievement_history
    ALTER COLUMN user_id DROP NOT NULL,
    ADD COLUMN IF NOT EXISTS subject_type      VARCHAR(10)  NOT NULL DEFAULT 'PERSON', -- PERSON | UNIT
    ADD COLUMN IF NOT EXISTS department_id     VARCHAR(255),                           -- bắt buộc khi subject_type = UNIT
    ADD COLUMN IF NOT EXISTS code              VARCHAR(40),                            -- mã chuẩn (AchievementCode); OTHER = nội dung tự do
    ADD COLUMN IF NOT EXISTS decision_date     DATE,
    ADD COLUMN IF NOT EXISTS issuing_authority VARCHAR(255),
    ADD COLUMN IF NOT EXISTS source            VARCHAR(20)  NOT NULL DEFAULT 'SELF_DECLARED', -- SELF_DECLARED | TCHC_IMPORT | SYSTEM
    ADD COLUMN IF NOT EXISTS status            VARCHAR(10)  NOT NULL DEFAULT 'PENDING',       -- PENDING | VERIFIED | REJECTED
    ADD COLUMN IF NOT EXISTS reviewed_by       VARCHAR(255),
    ADD COLUMN IF NOT EXISTS reviewed_at       TIMESTAMP WITH TIME ZONE,
    ADD COLUMN IF NOT EXISTS review_note       VARCHAR(500),
    ADD COLUMN IF NOT EXISTS created_by        VARCHAR(255);

ALTER TABLE ees_achievement_history DROP CONSTRAINT IF EXISTS ck_achievement_history_subject;
ALTER TABLE ees_achievement_history ADD CONSTRAINT ck_achievement_history_subject CHECK (
    (subject_type = 'PERSON' AND user_id IS NOT NULL) OR (subject_type = 'UNIT' AND department_id IS NOT NULL));

CREATE INDEX IF NOT EXISTS idx_achievement_history_unit   ON ees_achievement_history (department_id, kind, academic_year);
CREATE INDEX IF NOT EXISTS idx_achievement_history_status ON ees_achievement_history (status);

-- Ánh xạ nội dung tự do đã nhập trước đây sang mã chuẩn (không khớp thì để OTHER, giữ nguyên nội dung).
UPDATE ees_achievement_history SET code = CASE
    WHEN kind = 'RATING' AND content ILIKE '%xuất sắc%'                    THEN 'HOAN_THANH_XUAT_SAC_NHIEM_VU'
    WHEN kind = 'RATING' AND content ILIKE '%không hoàn thành%'            THEN 'KHONG_HOAN_THANH_NHIEM_VU'
    WHEN kind = 'RATING' AND content ILIKE '%tốt%'                         THEN 'HOAN_THANH_TOT_NHIEM_VU'
    WHEN kind = 'RATING' AND content ILIKE '%hoàn thành nhiệm vụ%'         THEN 'HOAN_THANH_NHIEM_VU'
    WHEN kind = 'TITLE'  AND content ILIKE '%toàn quốc%'                   THEN 'CHIEN_SI_THI_DUA_TOAN_QUOC'
    WHEN kind = 'TITLE'  AND (content ILIKE '%cấp bộ%' OR content ILIKE '%thi đua bộ%') THEN 'CHIEN_SI_THI_DUA_BO'
    WHEN kind = 'TITLE'  AND (content ILIKE '%cơ sở%' OR content ILIKE '%CSTĐCS%')      THEN 'CHIEN_SI_THI_DUA_CO_SO'
    WHEN kind = 'TITLE'  AND content ILIKE '%tiên tiến%'                   THEN 'LAO_DONG_TIEN_TIEN'
    WHEN kind = 'AWARD'  AND content ILIKE '%thủ tướng%'                   THEN 'BANG_KHEN_THU_TUONG'
    WHEN kind = 'AWARD'  AND content ILIKE '%bằng khen%'                   THEN 'BANG_KHEN_BO'
    WHEN kind = 'AWARD'  AND content ILIKE '%giấy khen%'                   THEN 'GIAY_KHEN_HIEU_TRUONG'
    WHEN kind = 'AWARD'  AND content ILIKE '%huân chương%'                 THEN 'HUAN_CHUONG_LAO_DONG'
    WHEN kind = 'AWARD'  AND content ILIKE '%kỷ niệm chương%'              THEN 'KY_NIEM_CHUONG'
    ELSE 'OTHER' END
WHERE code IS NULL;
