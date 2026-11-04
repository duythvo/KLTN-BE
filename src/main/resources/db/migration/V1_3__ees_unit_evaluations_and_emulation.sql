-- ==============================================================================
-- Migration V1_3: Bảng Đánh giá Đơn vị & Bình xét Thi đua cấp Đơn vị (Phase 3)
-- Tuân thủ Công văn 882/ĐHCN-TCHC:
--   - Mẫu 06 (Báo cáo công tác), Mẫu 07 (Phiếu tự chấm điểm), Mẫu 08 (Biên bản họp đơn vị)
--   - Tờ trình 01, Biên bản họp thi đua 02, Bảng tổng hợp Mẫu 03
--   - Kiểm soát tỷ lệ trần 15% CSTĐCS và cơ chế Soft-block giải trình
-- ==============================================================================

-- 1. Bảng Đánh giá chất lượng tập thể đơn vị (Mẫu 06, 07, 08)
CREATE TABLE IF NOT EXISTS ees_unit_evaluations (
    id VARCHAR(36) PRIMARY KEY,
    period_id VARCHAR(36) NOT NULL REFERENCES ees_evaluation_periods(id) ON DELETE CASCADE,
    department_id VARCHAR(36) NOT NULL REFERENCES departments(department_id) ON DELETE CASCADE,
    status VARCHAR(32) NOT NULL DEFAULT 'DRAFT',
    
    -- Mẫu 06: Báo cáo công tác
    work_report_summary TEXT,
    
    -- Mẫu 07: Phiếu chấm điểm chất lượng
    criteria_scores_json TEXT,
    total_self_score DOUBLE PRECISION DEFAULT 0.0,
    proposed_rating VARCHAR(64) NOT NULL DEFAULT 'HOAN_THANH_TOT_NHIEM_VU',
    
    -- Ma trận kỷ luật "Worst-case Wins"
    max_discipline_severity VARCHAR(32),
    is_rating_capped BOOLEAN DEFAULT FALSE,
    rating_cap VARCHAR(64),
    cap_reason TEXT,
    
    -- Mẫu 08: Biên bản họp đánh giá đơn vị
    meeting_minutes_summary TEXT,
    meeting_date DATE,
    attendee_count INT DEFAULT 0,
    total_staff_count INT DEFAULT 0,
    vote_ratio DOUBLE PRECISION DEFAULT 0.0,
    
    -- Thẩm định cấp Trường
    appraisal_score DOUBLE PRECISION,
    appraisal_rating VARCHAR(64),
    appraisal_comment TEXT,
    
    -- Khóa lạc quan chống Lost Update
    version BIGINT NOT NULL DEFAULT 0,
    
    submitted_at TIMESTAMP WITH TIME ZONE,
    submitted_by VARCHAR(36),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by VARCHAR(36),
    updated_by VARCHAR(36),
    
    CONSTRAINT uq_ees_unit_eval_period_dept UNIQUE (period_id, department_id)
);

CREATE INDEX IF NOT EXISTS idx_ees_unit_eval_period ON ees_unit_evaluations(period_id);
CREATE INDEX IF NOT EXISTS idx_ees_unit_eval_dept ON ees_unit_evaluations(department_id);
CREATE INDEX IF NOT EXISTS idx_ees_unit_eval_status ON ees_unit_evaluations(status);

-- 2. Bảng Hồ sơ đề nghị thi đua cấp Đơn vị (Tờ trình 01, Biên bản 02, Trần 15%)
CREATE TABLE IF NOT EXISTS ees_emulation_dossiers (
    id VARCHAR(36) PRIMARY KEY,
    period_id VARCHAR(36) NOT NULL REFERENCES ees_evaluation_periods(id) ON DELETE CASCADE,
    department_id VARCHAR(36) NOT NULL REFERENCES departments(department_id) ON DELETE CASCADE,
    status VARCHAR(32) NOT NULL DEFAULT 'DRAFT',
    
    -- Tờ trình 01
    proposal_number VARCHAR(64),
    proposal_date DATE,
    unit_title_proposed VARCHAR(64) DEFAULT 'NONE',
    
    -- Biên bản 02
    meeting_minutes_number VARCHAR(64),
    meeting_date DATE,
    attendee_count INT DEFAULT 0,
    absent_count INT DEFAULT 0,
    
    -- Kiểm soát trần 15% CSTĐCS
    total_eligible_ldtt INT NOT NULL DEFAULT 0,
    cstdcs_quota INT NOT NULL DEFAULT 0,
    cstdcs_nominated_count INT NOT NULL DEFAULT 0,
    is_ceiling_exceeded BOOLEAN NOT NULL DEFAULT FALSE,
    
    -- Cơ chế Soft-block giải trình (< 7 LĐTT hoặc vượt trần)
    has_exception_explanation BOOLEAN NOT NULL DEFAULT FALSE,
    exception_explanation_text TEXT,
    exception_attachment_url VARCHAR(512),
    
    -- Bản scan xác nhận
    scanned_proposal_url VARCHAR(512),
    scanned_minutes_url VARCHAR(512),
    
    -- Ý kiến phản hồi / Trả về từ Hội đồng Trường
    council_note TEXT,
    
    -- Khóa lạc quan chống race condition
    version BIGINT NOT NULL DEFAULT 0,
    
    submitted_at TIMESTAMP WITH TIME ZONE,
    submitted_by VARCHAR(36),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by VARCHAR(36),
    updated_by VARCHAR(36),
    
    CONSTRAINT uq_ees_emul_dossier_period_dept UNIQUE (period_id, department_id)
);

CREATE INDEX IF NOT EXISTS idx_ees_emul_dossier_period ON ees_emulation_dossiers(period_id);
CREATE INDEX IF NOT EXISTS idx_ees_emul_dossier_dept ON ees_emulation_dossiers(department_id);
CREATE INDEX IF NOT EXISTS idx_ees_emul_dossier_status ON ees_emulation_dossiers(status);

-- 3. Bảng Chi tiết danh sách cá nhân & tập thể đề xuất danh hiệu (Bảng tổng hợp Mẫu 03)
CREATE TABLE IF NOT EXISTS ees_emulation_nominations (
    id VARCHAR(36) PRIMARY KEY,
    dossier_id VARCHAR(36) NOT NULL REFERENCES ees_emulation_dossiers(id) ON DELETE CASCADE,
    user_id VARCHAR(36) REFERENCES users(id) ON DELETE SET NULL,
    nomination_type VARCHAR(32) NOT NULL DEFAULT 'INDIVIDUAL',
    award_title VARCHAR(64) NOT NULL,
    is_recommended BOOLEAN NOT NULL DEFAULT TRUE,
    
    -- Kết quả biểu quyết tại đơn vị
    vote_count INT DEFAULT 0,
    vote_total INT DEFAULT 0,
    vote_percentage DOUBLE PRECISION DEFAULT 0.0,
    
    note TEXT,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_ees_nominations_dossier ON ees_emulation_nominations(dossier_id);
CREATE INDEX IF NOT EXISTS idx_ees_nominations_user ON ees_emulation_nominations(user_id);
CREATE INDEX IF NOT EXISTS idx_ees_nominations_title ON ees_emulation_nominations(award_title);
