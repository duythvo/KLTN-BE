-- Bộ hồ sơ đơn vị đã nộp: dữ liệu đã chốt của từng tài liệu (Mẫu 07, Mẫu 01/03/6, mẫu bổ sung) lúc Ký nộp.
-- File Word tạo khi có người mở lần đầu rồi lưu lại (file_key); không còn lưu hàng loạt trên trình duyệt.
CREATE TABLE IF NOT EXISTS ees_dossier_snapshot (
    id            varchar(36)  PRIMARY KEY,
    dossier_id    varchar(36)  NOT NULL REFERENCES ees_emulation_dossiers(id) ON DELETE CASCADE,
    archive_key   varchar(160) NOT NULL,
    template_id   varchar(255) NOT NULL,
    version_id    varchar(255) NOT NULL,
    values_json   jsonb        NOT NULL,
    context_json  jsonb,
    file_name     varchar(255) NOT NULL,
    file_key      varchar(500),
    created_at    timestamp    NOT NULL DEFAULT now(),
    CONSTRAINT uq_ees_dossier_snapshot_key UNIQUE (dossier_id, archive_key)
);
CREATE INDEX IF NOT EXISTS idx_ees_dossier_snapshot_dossier ON ees_dossier_snapshot(dossier_id);
