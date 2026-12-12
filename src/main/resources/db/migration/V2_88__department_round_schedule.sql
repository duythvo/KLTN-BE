-- 2026-12-12: lịch con cấp khoa trong một đợt sáng kiến — mỗi khoa tự đặt giai đoạn Nộp ở khoa → Chấm điểm ở khoa,
-- nằm trong khung QLKH (từ đầu giai đoạn Nộp đến hết giai đoạn Chấm cấp Khoa của đợt). Không có dòng = khoa theo lịch đợt.
CREATE TABLE IF NOT EXISTS department_round_schedule (
    id                  VARCHAR(36) PRIMARY KEY,
    innovation_round_id VARCHAR(36) NOT NULL REFERENCES innovation_rounds(id) ON DELETE CASCADE,
    department_id       VARCHAR(36) NOT NULL REFERENCES departments(department_id) ON DELETE CASCADE,
    submission_start    DATE NOT NULL,
    submission_end      DATE NOT NULL,
    scoring_start       DATE NOT NULL,
    scoring_end         DATE NOT NULL,
    updated_by          VARCHAR(100),
    updated_at          TIMESTAMP,
    CONSTRAINT uq_department_round_schedule UNIQUE (innovation_round_id, department_id),
    CONSTRAINT ck_department_round_schedule_order CHECK (submission_start <= submission_end AND scoring_start <= scoring_end
        AND submission_start <= scoring_start AND submission_end <= scoring_end)
);
