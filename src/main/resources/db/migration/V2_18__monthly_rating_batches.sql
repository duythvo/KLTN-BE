-- PHASE-09 / Giai đoạn 2: Thư ký Khoa nạp điểm tháng theo lô → Phòng TC-HC duyệt → ban hành.
-- ees_monthly_ratings giữ vai trò BẢNG ĐIỂM CHÍNH THỨC (chỉ chứa điểm đã ban hành; engine chỉ đọc bảng này).
-- Điểm Thư ký nạp nằm ở bảng lô (batch + items) cho đến khi TC-HC ban hành thì mới chép sang bảng chính thức.

-- Sửa lỗi có sẵn: V1_1 khai báo rating VARCHAR(10) nhưng các giá trị NGHI_THAI_SAN (13), KHONG_XEP_LOAI (14) dài hơn.
ALTER TABLE ees_monthly_ratings ALTER COLUMN rating TYPE VARCHAR(20);

CREATE TABLE IF NOT EXISTS ees_monthly_rating_batches (
    id               VARCHAR(255) PRIMARY KEY,
    period_id        VARCHAR(36)  NOT NULL,
    department_id    VARCHAR(255),                       -- NULL = TC-HC nạp cho toàn trường
    status           VARCHAR(20)  NOT NULL,              -- SUBMITTED | PUBLISHED | REJECTED | WITHDRAWN
    source_file_name VARCHAR(255),
    item_count       INTEGER      NOT NULL DEFAULT 0,
    submitted_by     VARCHAR(255),
    submitted_at     TIMESTAMP WITH TIME ZONE NOT NULL,
    reviewed_by      VARCHAR(255),
    reviewed_at      TIMESTAMP WITH TIME ZONE,
    reject_reason    VARCHAR(500),
    CONSTRAINT fk_mr_batch_period FOREIGN KEY (period_id) REFERENCES ees_evaluation_periods(id) ON DELETE CASCADE
);
CREATE INDEX IF NOT EXISTS idx_mr_batch_period_dept ON ees_monthly_rating_batches (period_id, department_id, status);

CREATE TABLE IF NOT EXISTS ees_monthly_rating_batch_items (
    id       VARCHAR(255) PRIMARY KEY,
    batch_id VARCHAR(255) NOT NULL,
    user_id  VARCHAR(36)  NOT NULL,
    month    INTEGER      NOT NULL CHECK (month BETWEEN 1 AND 12),
    year     INTEGER      NOT NULL,
    rating   VARCHAR(20)  NOT NULL,
    note     TEXT,
    CONSTRAINT fk_mr_item_batch FOREIGN KEY (batch_id) REFERENCES ees_monthly_rating_batches(id) ON DELETE CASCADE,
    CONSTRAINT uk_mr_item_user_month UNIQUE (batch_id, user_id, month, year)
);
CREATE INDEX IF NOT EXISTS idx_mr_item_batch ON ees_monthly_rating_batch_items (batch_id);
