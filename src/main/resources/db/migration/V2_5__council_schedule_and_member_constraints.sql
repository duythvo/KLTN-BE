-- =============================================================================
-- V2_4: Lịch làm việc của Hội đồng + ràng buộc toàn vẹn cho council_member
--   1. councils.start_date / end_date (ngày lịch, bao gồm) + CHECK start <= end
--   2. council_member: UNIQUE (council_id, user_id)  — chống thêm trùng 1 user
--   3. council_member: mỗi hội đồng tối đa 1 CHU_TICH và 1 THU_KY (partial unique index)
-- Idempotent: an toàn với DB đã được Hibernate ddl-auto tạo bảng trước đó.
-- Ràng buộc "nằm trong giai đoạn chấm của đợt" là ràng buộc liên bảng, được
-- kiểm ở tầng service (CouncilSchedule) vì giai đoạn có thể bị thay thế khi sửa đợt.
-- =============================================================================

ALTER TABLE councils ADD COLUMN IF NOT EXISTS start_date TIMESTAMP;
ALTER TABLE councils ADD COLUMN IF NOT EXISTS end_date   TIMESTAMP;

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'ck_council_schedule_order') THEN
        ALTER TABLE councils
            ADD CONSTRAINT ck_council_schedule_order
            CHECK (start_date IS NULL OR end_date IS NULL OR start_date <= end_date);
    END IF;
END $$;

-- Ràng buộc chống trùng thành viên. Không tự xóa bản ghi trùng (sẽ cascade mất phiếu chấm);
-- nếu dữ liệu cũ đang trùng thì cảnh báo để xử lý tay, service vẫn chặn ở tầng ứng dụng.
DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conrelid = 'council_member'::regclass
          AND contype = 'u'
          AND conname = 'uk_council_member_user'
    ) THEN
        RETURN;
    END IF;

    IF EXISTS (
        SELECT 1 FROM council_member GROUP BY council_id, user_id HAVING COUNT(*) > 1
    ) THEN
        RAISE WARNING 'council_member có bản ghi trùng (council_id, user_id) — bỏ qua tạo uk_council_member_user, cần dọn dữ liệu thủ công';
    ELSE
        ALTER TABLE council_member
            ADD CONSTRAINT uk_council_member_user UNIQUE (council_id, user_id);
    END IF;
END $$;

DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM council_member
        WHERE role IN ('CHU_TICH', 'THU_KY')
        GROUP BY council_id, role HAVING COUNT(*) > 1
    ) THEN
        RAISE WARNING 'Có hội đồng nhiều hơn 1 Chủ tịch/Thư ký — bỏ qua tạo uk_council_member_single_leader';
    ELSE
        CREATE UNIQUE INDEX IF NOT EXISTS uk_council_member_single_leader
            ON council_member (council_id, role)
            WHERE role IN ('CHU_TICH', 'THU_KY');
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_council_member_user_only ON council_member (user_id);
CREATE INDEX IF NOT EXISTS idx_council_round_status ON councils (round_id, status);
