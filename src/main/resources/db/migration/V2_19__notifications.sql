-- PHASE-09 / Giai đoạn 4: Thông báo trong ứng dụng (chuông thông báo trên Header).
CREATE TABLE IF NOT EXISTS ees_notifications (
    id             VARCHAR(255) PRIMARY KEY,
    user_id        VARCHAR(255) NOT NULL,
    title          VARCHAR(255) NOT NULL,
    content        TEXT,
    type           VARCHAR(40)  NOT NULL, -- REMINDER_DEADLINE | DOSSIER_RETURNED | MONTHLY_RATING_PUBLISHED | MONTHLY_RATING_BATCH_REJECTED
    reference_link VARCHAR(500),
    is_read        BOOLEAN      NOT NULL DEFAULT FALSE,
    read_at        TIMESTAMP WITH TIME ZONE,
    dedup_key      VARCHAR(255),          -- chống gửi trùng (ví dụ nhắc hạn chạy lại nhiều lần / nhiều máy chủ)
    created_at     TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uk_notification_dedup UNIQUE (dedup_key)
);
CREATE INDEX IF NOT EXISTS idx_notification_user_unread ON ees_notifications (user_id, is_read, created_at DESC);
