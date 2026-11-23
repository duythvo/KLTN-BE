-- Flyway callback (chạy trước mỗi lần migrate, idempotent). KHÔNG đổi nội dung các file V* đã chạy ở môi trường khác (checksum).
--
-- Vì sao: database đã có dữ liệu được ứng dụng ghi theo tên trạng thái MỚI trong lúc Flyway bị tắt (lịch sử dừng ở V2.6),
-- nên khi migrate tiếp:
--   • V2_7 thêm CHECK theo tên trạng thái CŨ của đợt sáng kiến → hỏng nếu đã có 'COMPLETE' / 'DISABLED';
--   • V2_12 thêm các ràng buộc có thể đã tồn tại (do Hibernate tạo) → hỏng vì trùng tên.
-- Callback đưa dữ liệu / ràng buộc về đúng trạng thái mà migration đó mong đợi; migration sau (V2_8) đổi lại tên mới như thiết kế.
-- Database mới (chưa có bảng) hoặc đã qua các phiên bản này: không làm gì.
DO $$
DECLARE status_check RECORD;
BEGIN
    IF to_regclass('public.flyway_schema_history') IS NULL THEN
        RETURN;
    END IF;

    -- V2_7: COMPLETE → COMPLETED, DISABLED → CANCELLED (V2_8 đổi lại COMPLETED → COMPLETE, CANCELLED → DISABLED)
    IF to_regclass('public.innovation_rounds') IS NOT NULL THEN
        IF NOT EXISTS (SELECT 1 FROM flyway_schema_history WHERE version = '2.7' AND success) THEN
            -- bỏ mọi CHECK một cột trên trạng thái (kể cả ck_innovation_round_status_v3 đã có sẵn) — V2_8 tạo lại bản chuẩn
            FOR status_check IN
                SELECT c.conname FROM pg_constraint c
                WHERE c.conrelid = 'innovation_rounds'::regclass AND c.contype = 'c'
                  AND cardinality(c.conkey) = 1
                  AND (SELECT attnum FROM pg_attribute
                       WHERE attrelid = c.conrelid AND attname = 'innovation_round_status') = ANY(c.conkey)
            LOOP
                EXECUTE format('ALTER TABLE innovation_rounds DROP CONSTRAINT %I', status_check.conname);
            END LOOP;
            UPDATE innovation_rounds
            SET innovation_round_status = CASE innovation_round_status
                WHEN 'COMPLETE' THEN 'COMPLETED'
                WHEN 'DISABLED' THEN 'CANCELLED'
            END
            WHERE innovation_round_status IN ('COMPLETE', 'DISABLED');
        END IF;
    END IF;

    -- V2_12: các ràng buộc V2_12 sẽ tạo lại (cùng định nghĩa) — bỏ bản có sẵn để không trùng tên
    IF NOT EXISTS (SELECT 1 FROM flyway_schema_history WHERE version = '2.12' AND success) THEN
        IF to_regclass('public.innovation_decision') IS NOT NULL THEN
            ALTER TABLE innovation_decision DROP CONSTRAINT IF EXISTS ck_scoring_passing_score;
            ALTER TABLE innovation_decision DROP CONSTRAINT IF EXISTS ck_scoring_library_flags;
            ALTER TABLE innovation_decision DROP CONSTRAINT IF EXISTS fk_scoring_rule_source;
        END IF;
        IF to_regclass('public.scoring_criteria') IS NOT NULL THEN
            ALTER TABLE scoring_criteria DROP CONSTRAINT IF EXISTS ck_scoring_mode;
        END IF;
    END IF;
END $$;
