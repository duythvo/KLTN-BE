-- Luồng ký nhiều bước của biểu mẫu V3: người lập gửi văn bản, từng bước ký theo thứ tự cấu hình trong mẫu (cùng bước = ký song song).
CREATE TABLE IF NOT EXISTS template_sign_requests (
    sign_request_id      VARCHAR(36)  PRIMARY KEY,
    form_template_id     VARCHAR(255) NOT NULL REFERENCES form_template (formt_template_id) ON DELETE CASCADE,
    template_version_id  VARCHAR(255) NOT NULL REFERENCES template_version (template_version_id) ON DELETE CASCADE,
    title                VARCHAR(255) NOT NULL,
    values_json          JSONB        NOT NULL,
    context_json         JSONB,
    fingerprint          VARCHAR(64)  NOT NULL,
    status               VARCHAR(16)  NOT NULL,
    current_step         INTEGER,
    created_by           VARCHAR(36)  NOT NULL,
    return_reason        VARCHAR(1000),
    returned_by          VARCHAR(36),
    version              BIGINT       NOT NULL DEFAULT 0,
    created_at           TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at           TIMESTAMP WITH TIME ZONE
);
CREATE INDEX IF NOT EXISTS idx_sign_requests_creator ON template_sign_requests (created_by);

CREATE TABLE IF NOT EXISTS template_sign_steps (
    sign_step_id     VARCHAR(36)  PRIMARY KEY,
    sign_request_id  VARCHAR(36)  NOT NULL REFERENCES template_sign_requests (sign_request_id) ON DELETE CASCADE,
    step             INTEGER      NOT NULL,
    field_name       VARCHAR(128) NOT NULL,
    field_label      VARCHAR(2000),
    signer_kind      VARCHAR(32)  NOT NULL,
    signer_role      VARCHAR(64),
    assignee_id      VARCHAR(36),
    status           VARCHAR(16)  NOT NULL,
    signature_image  TEXT,
    signer_name      VARCHAR(255),
    signed_at        TIMESTAMP WITH TIME ZONE,
    fingerprint      VARCHAR(64)
);
CREATE INDEX IF NOT EXISTS idx_sign_steps_assignee ON template_sign_steps (assignee_id, status);
