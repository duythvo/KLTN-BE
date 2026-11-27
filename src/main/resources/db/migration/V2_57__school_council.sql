-- GĐ4 Công bố (2026-11-27): Hội đồng trường duyệt từng khoa. Mỗi đợt một hội đồng; thành viên chốt khi tạo, không sửa.
-- Phiếu từng khoa dùng lại ees_vote_sessions (kind = SCHOOL_UNIT, department_id = khoa), ees_ballots, ees_vote_participations.
CREATE TABLE IF NOT EXISTS ees_school_councils (
    id         VARCHAR(36)  PRIMARY KEY,
    period_id  VARCHAR(36)  NOT NULL UNIQUE,
    name       VARCHAR(255) NOT NULL,
    created_by VARCHAR(100),
    created_at TIMESTAMP    NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS ees_school_council_members (
    council_id VARCHAR(36)  NOT NULL REFERENCES ees_school_councils(id) ON DELETE CASCADE,
    user_id    VARCHAR(255) NOT NULL,
    PRIMARY KEY (council_id, user_id)
);
