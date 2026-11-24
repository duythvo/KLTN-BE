-- deploy_v6: Mẫu bổ sung (loại EES:BO_SUNG) — giá trị người điền theo từng hồ sơ:
-- PERSON = viên chức (owner = hồ sơ cá nhân), PARTY = chi bộ nhận xét (owner = hồ sơ cá nhân), UNIT = đơn vị (owner = hồ sơ đơn vị).
CREATE TABLE IF NOT EXISTS ees_supplement_values (
    id          VARCHAR(36)  PRIMARY KEY,
    period_id   VARCHAR(36)  NOT NULL REFERENCES ees_evaluation_periods (id) ON DELETE CASCADE,
    template_id VARCHAR(255) NOT NULL,
    owner_type  VARCHAR(16)  NOT NULL,
    owner_id    VARCHAR(36)  NOT NULL,
    values_json TEXT,
    updated_at  TIMESTAMP    NOT NULL DEFAULT now(),
    updated_by  VARCHAR(100),
    CONSTRAINT uk_supplement_owner UNIQUE (template_id, owner_type, owner_id)
);
