-- =============================================================================
-- Migration V2_1: Seniority Intervals (Interval Union) and Historical Awards
-- Phase 7: Advanced Awards & Seniority Evaluation (ADR-011)
-- =============================================================================

-- 1. Bảng quá trình công tác và thời gian ngắt quãng (ees_service_periods)
CREATE TABLE IF NOT EXISTS ees_service_periods (
    id VARCHAR(36) PRIMARY KEY,
    user_id VARCHAR(36) NOT NULL,
    personal_id VARCHAR(50),
    organization_name VARCHAR(255) NOT NULL,
    department_name VARCHAR(255),
    position_title VARCHAR(255),
    start_date DATE NOT NULL,
    end_date DATE, -- NULL nếu đang tiếp tục công tác
    period_type VARCHAR(50) NOT NULL DEFAULT 'WORKING', 
    -- WORKING: Đang làm việc tích lũy thâm niên
    -- UNPAID_LEAVE: Nghỉ không hưởng lương (trừ thâm niên)
    -- DISCIPLINARY_SUSPENSION: Tạm đình chỉ/Kỷ luật (trừ thâm niên)
    -- MATERNITY_LEAVE: Nghỉ thai sản (vẫn tính thâm niên theo Luật BHXH)
    -- STUDY_ABROAD: Đi học nâng cao chuyên môn (vẫn tính thâm niên)
    is_hazardous BOOLEAN NOT NULL DEFAULT FALSE, -- Công việc nặng nhọc, độc hại (giảm 5 năm KNC)
    notes TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_service_periods_user_id ON ees_service_periods(user_id);
CREATE INDEX IF NOT EXISTS idx_service_periods_personal_id ON ees_service_periods(personal_id);
CREATE INDEX IF NOT EXISTS idx_service_periods_dates ON ees_service_periods(start_date, end_date);

-- 2. Bảng lịch sử danh hiệu thi đua và xếp loại các năm trước (ees_historical_awards)
CREATE TABLE IF NOT EXISTS ees_historical_awards (
    id VARCHAR(36) PRIMARY KEY,
    user_id VARCHAR(36) NOT NULL,
    personal_id VARCHAR(50),
    academic_year VARCHAR(20) NOT NULL, -- Ví dụ: '2023-2024', '2024-2025', '2025-2026'
    award_type VARCHAR(50) NOT NULL,
    -- LAO_DONG_TIEN_TIEN
    -- CHIEN_SI_THI_DUA_CO_SO
    -- HOAN_THANH_XUAT_SAC_NHIEM_VU
    -- HOAN_THANH_TOT_NHIEM_VU
    -- CHIEN_SI_THI_DUA_BO
    -- BANG_KHEN_BO
    -- BANG_KHEN_THU_TUONG
    -- HUAN_CHUONG_LAO_DONG
    decision_number VARCHAR(100),
    decision_date DATE,
    awarded_by VARCHAR(255),
    has_initiative BOOLEAN NOT NULL DEFAULT FALSE,
    initiative_name VARCHAR(255),
    initiative_level VARCHAR(50), -- TRUONG, BO, TINH, TOAN_QUOC
    notes TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_historical_awards_user_id ON ees_historical_awards(user_id);
CREATE INDEX IF NOT EXISTS idx_historical_awards_personal_id ON ees_historical_awards(personal_id);
CREATE INDEX IF NOT EXISTS idx_historical_awards_year ON ees_historical_awards(academic_year);
CREATE INDEX IF NOT EXISTS idx_historical_awards_type ON ees_historical_awards(award_type);

