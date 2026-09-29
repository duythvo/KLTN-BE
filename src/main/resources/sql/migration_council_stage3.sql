-- ============================================================================
-- MIGRATION GIAI ĐOẠN 3 - MODULE HỘI ĐỒNG (idempotent, chạy lại được)
-- Thứ tự bắt buộc: chạy file này TRƯỚC khi khởi động app với entity đã sửa
-- (tránh Hibernate tạo cột mới rỗng song song với cột cũ còn dữ liệu).
--
-- Nội dung:
--   1) Sửa tên cột typo trên review_score: cotent -> content, update_at -> updated_at
--   2) Tạo bảng review_score nếu chưa tồn tại + bổ sung cột còn thiếu
--   3) Thêm cột version cho @Version optimistic locking trên councils
--   4) Unique constraint: council_member(council_id, user_id),
--      review_score(council_member_id, innovation_id) - kiểm tra trùng trước khi tạo
--   5) Index tra cứu phiếu chấm
-- ============================================================================

-- ── 1a. Gộp dữ liệu nếu cột cũ + cột mới cùng tồn tại ──────────────────────
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM information_schema.columns
               WHERE table_name = 'review_score' AND column_name = 'cotent')
       AND EXISTS (SELECT 1 FROM information_schema.columns
               WHERE table_name = 'review_score' AND column_name = 'content') THEN
        UPDATE review_score SET content = cotent WHERE content IS NULL;
        ALTER TABLE review_score DROP COLUMN cotent;
        RAISE NOTICE 'review_score: đã gộp dữ liệu cotent -> content';
    END IF;
END $$;

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM information_schema.columns
               WHERE table_name = 'review_score' AND column_name = 'update_at')
       AND EXISTS (SELECT 1 FROM information_schema.columns
               WHERE table_name = 'review_score' AND column_name = 'updated_at') THEN
        UPDATE review_score SET updated_at = update_at WHERE updated_at IS NULL;
        ALTER TABLE review_score DROP COLUMN update_at;
        RAISE NOTICE 'review_score: đã gộp dữ liệu update_at -> updated_at';
    END IF;
END $$;

-- ── 1b. Đổi tên cột typo (chỉ khi cột mới chưa tồn tại) ─────────────────────
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM information_schema.columns
               WHERE table_name = 'review_score' AND column_name = 'cotent')
       AND NOT EXISTS (SELECT 1 FROM information_schema.columns
               WHERE table_name = 'review_score' AND column_name = 'content') THEN
        ALTER TABLE review_score RENAME COLUMN cotent TO content;
        RAISE NOTICE 'review_score: đã đổi tên cotent -> content';
    END IF;
END $$;

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM information_schema.columns
               WHERE table_name = 'review_score' AND column_name = 'update_at')
       AND NOT EXISTS (SELECT 1 FROM information_schema.columns
               WHERE table_name = 'review_score' AND column_name = 'updated_at') THEN
        ALTER TABLE review_score RENAME COLUMN update_at TO updated_at;
        RAISE NOTICE 'review_score: đã đổi tên update_at -> updated_at';
    END IF;
END $$;

-- ── 2. Bảng review_score (tạo đúng schema nếu chưa có) ──────────────────────
CREATE TABLE IF NOT EXISTS review_score (
    review_score_id       VARCHAR(36) PRIMARY KEY,
    content               JSONB,
    score_level           VARCHAR(255),
    actual_score          INTEGER,
    created_at            TIMESTAMP,
    updated_at            TIMESTAMP,
    created_by            VARCHAR(100),
    updated_by            VARCHAR(100),
    innovation_id         VARCHAR(36),
    innovation_decision_id VARCHAR(36),
    council_member_id     VARCHAR(36),
    CONSTRAINT fk_review_score_council_member FOREIGN KEY (council_member_id)
        REFERENCES council_member (council_member_id) ON DELETE CASCADE
);

-- Bổ sung cột còn thiếu (bảng đã tồn tại từ ddl-auto nhưng thiếu cột)
ALTER TABLE review_score ADD COLUMN IF NOT EXISTS content JSONB;
ALTER TABLE review_score ADD COLUMN IF NOT EXISTS score_level VARCHAR(255);
ALTER TABLE review_score ADD COLUMN IF NOT EXISTS actual_score INTEGER;
ALTER TABLE review_score ADD COLUMN IF NOT EXISTS created_at TIMESTAMP;
ALTER TABLE review_score ADD COLUMN IF NOT EXISTS updated_at TIMESTAMP;
ALTER TABLE review_score ADD COLUMN IF NOT EXISTS created_by VARCHAR(100);
ALTER TABLE review_score ADD COLUMN IF NOT EXISTS updated_by VARCHAR(100);
ALTER TABLE review_score ADD COLUMN IF NOT EXISTS innovation_id VARCHAR(36);
ALTER TABLE review_score ADD COLUMN IF NOT EXISTS innovation_decision_id VARCHAR(36);
ALTER TABLE review_score ADD COLUMN IF NOT EXISTS council_member_id VARCHAR(36);

-- ── 3. Optimistic locking cho Council (@Version) ─────────────────────────────
ALTER TABLE councils ADD COLUMN IF NOT EXISTS version BIGINT;
UPDATE councils SET version = 0 WHERE version IS NULL;

-- ── 4. Unique constraint (bỏ qua nếu đã có dữ liệu trùng) ───────────────────
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM information_schema.table_constraints
                   WHERE constraint_name = 'uk_council_member_user') THEN
        IF EXISTS (
            SELECT council_id, user_id FROM council_member
            GROUP BY council_id, user_id HAVING COUNT(*) > 1 LIMIT 1
        ) THEN
            RAISE NOTICE 'SKIP uk_council_member_user: đã tồn tại dữ liệu trùng (council_id, user_id)';
        ELSE
            ALTER TABLE council_member ADD CONSTRAINT uk_council_member_user UNIQUE (council_id, user_id);
            RAISE NOTICE 'Đã tạo uk_council_member_user';
        END IF;
    END IF;
END $$;

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM information_schema.table_constraints
                   WHERE constraint_name = 'uk_review_score_member_innovation') THEN
        IF EXISTS (
            SELECT council_member_id, innovation_id FROM review_score
            GROUP BY council_member_id, innovation_id HAVING COUNT(*) > 1 LIMIT 1
        ) THEN
            RAISE NOTICE 'SKIP uk_review_score_member_innovation: đã tồn tại dữ liệu trùng';
        ELSE
            ALTER TABLE review_score ADD CONSTRAINT uk_review_score_member_innovation
                UNIQUE (council_member_id, innovation_id);
            RAISE NOTICE 'Đã tạo uk_review_score_member_innovation';
        END IF;
    END IF;
END $$;

-- ── 5. Index tra cứu phiếu chấm theo thành viên + sáng kiến ─────────────────
CREATE INDEX IF NOT EXISTS idx_review_score_member_innovation
    ON review_score (council_member_id, innovation_id);
