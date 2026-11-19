-- A staff member's own emulation history (ratings, titles, awards of past years), entered by themselves.
CREATE TABLE IF NOT EXISTS ees_personal_history (
    id              VARCHAR(255) PRIMARY KEY,
    user_id         VARCHAR(255) NOT NULL,
    kind            VARCHAR(10)  NOT NULL,
    academic_year   VARCHAR(9)   NOT NULL,
    content         VARCHAR(500) NOT NULL,
    decision_number VARCHAR(200),
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at      TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_personal_history_user ON ees_personal_history (user_id, kind, academic_year);
