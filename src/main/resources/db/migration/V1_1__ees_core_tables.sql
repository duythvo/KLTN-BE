-- ============================================================================
-- V1_1__ees_core_tables.sql
-- Migration for IUH-EES (Đánh giá xếp loại & Thi đua khen thưởng) Core Tables
-- ============================================================================

-- 1. Bảng Chi bộ Đảng (Party Cell)
CREATE TABLE IF NOT EXISTS ees_party_cells (
    id VARCHAR(36) PRIMARY KEY,
    code VARCHAR(50) NOT NULL UNIQUE,
    name VARCHAR(255) NOT NULL,
    secretary_id VARCHAR(36),
    description TEXT,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_party_cell_secretary FOREIGN KEY (secretary_id) REFERENCES users(user_id) ON DELETE SET NULL
);

-- 2. Bổ sung cờ nghiệp vụ EES cho bảng users
ALTER TABLE users ADD COLUMN IF NOT EXISTS is_manager BOOLEAN DEFAULT FALSE;
ALTER TABLE users ADD COLUMN IF NOT EXISTS is_party_member BOOLEAN DEFAULT FALSE;
ALTER TABLE users ADD COLUMN IF NOT EXISTS is_hazardous_job BOOLEAN DEFAULT FALSE;
ALTER TABLE users ADD COLUMN IF NOT EXISTS party_cell_id VARCHAR(36);

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM information_schema.table_constraints
                   WHERE constraint_name = 'fk_users_party_cell') THEN
        ALTER TABLE users ADD CONSTRAINT fk_users_party_cell 
            FOREIGN KEY (party_cell_id) REFERENCES ees_party_cells(id) ON DELETE SET NULL;
    END IF;
END $$;

-- 3. Bảng Kỳ đánh giá năm học (Evaluation Period)
CREATE TABLE IF NOT EXISTS ees_evaluation_periods (
    id VARCHAR(36) PRIMARY KEY,
    academic_year VARCHAR(50) NOT NULL UNIQUE, -- Ví dụ: "2026-2027"
    name VARCHAR(255) NOT NULL,
    start_date TIMESTAMP NOT NULL,
    personal_deadline TIMESTAMP NOT NULL,      -- Mốc 10/7: Kê khai cá nhân đóng
    unit_deadline TIMESTAMP NOT NULL,          -- Mốc 20/7 16h00: Nộp hồ sơ đơn vị
    end_date TIMESTAMP NOT NULL,               -- Mốc 31/7: Hoàn tất toàn trường
    status VARCHAR(50) NOT NULL DEFAULT 'OPEN', -- DRAFT, OPEN, CLOSED, ARCHIVED
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    created_by VARCHAR(100),
    updated_by VARCHAR(100)
);

-- 4. Bảng Tập tham số Quy tắc Thi đua có phiên bản (RuleSet)
CREATE TABLE IF NOT EXISTS ees_rule_sets (
    id VARCHAR(36) PRIMARY KEY,
    rule_version VARCHAR(50) NOT NULL,
    period_id VARCHAR(36) NOT NULL,
    parameters_json JSONB NOT NULL,
    description TEXT,
    is_active BOOLEAN DEFAULT TRUE,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    created_by VARCHAR(100),
    CONSTRAINT fk_ruleset_period FOREIGN KEY (period_id) REFERENCES ees_evaluation_periods(id) ON DELETE CASCADE,
    CONSTRAINT uk_ruleset_period_version UNIQUE (period_id, rule_version)
);

-- 5. Bảng Xếp loại thi đua hàng tháng (Monthly Emulation Rating)
CREATE TABLE IF NOT EXISTS ees_monthly_ratings (
    id VARCHAR(36) PRIMARY KEY,
    user_id VARCHAR(36) NOT NULL,
    period_id VARCHAR(36) NOT NULL,
    month INTEGER NOT NULL CHECK (month BETWEEN 1 AND 12),
    year INTEGER NOT NULL,
    rating VARCHAR(10) NOT NULL, -- Enum: A, B, C, D, KHONG_XEP_LOAI, NGHI_THAI_SAN, NGHI_OM
    note TEXT,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    created_by VARCHAR(100),
    CONSTRAINT fk_monthly_rating_user FOREIGN KEY (user_id) REFERENCES users(user_id) ON DELETE CASCADE,
    CONSTRAINT fk_monthly_rating_period FOREIGN KEY (period_id) REFERENCES ees_evaluation_periods(id) ON DELETE CASCADE,
    CONSTRAINT uk_monthly_rating_user_month_year UNIQUE (user_id, period_id, month, year)
);

-- 6. Bảng Hồ sơ Kỷ luật (Discipline Record)
CREATE TABLE IF NOT EXISTS ees_discipline_records (
    id VARCHAR(36) PRIMARY KEY,
    user_id VARCHAR(36) NOT NULL,
    department_id VARCHAR(36),
    decision_number VARCHAR(100) NOT NULL,
    discipline_level VARCHAR(50) NOT NULL, -- KHIEN_TRACH, CANH_CAO, HA_BAC_LUONG, BUOC_THOI_VIEC
    effective_from DATE NOT NULL,
    effective_to DATE,
    reason TEXT NOT NULL,
    issued_by VARCHAR(255),
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_discipline_user FOREIGN KEY (user_id) REFERENCES users(user_id) ON DELETE CASCADE,
    CONSTRAINT fk_discipline_dept FOREIGN KEY (department_id) REFERENCES departments(department_id) ON DELETE SET NULL
);

-- 7. BẢNG NHẬT KÝ KIỂM TOÁN AN TOÀN BẤT BIẾN (AuditLog - Tuân thủ NĐ 13/2023/NĐ-CP)
CREATE TABLE IF NOT EXISTS ees_audit_logs (
    id VARCHAR(36) PRIMARY KEY,
    actor_id VARCHAR(100) NOT NULL,
    actor_role VARCHAR(100),
    action_type VARCHAR(100) NOT NULL, -- VIEW_PII, SUBMIT, APPROVE, REJECT, RECALCULATE, LOGIN
    target_entity_type VARCHAR(100) NOT NULL,
    target_entity_id VARCHAR(100) NOT NULL,
    ip_address VARCHAR(50),
    user_agent VARCHAR(500),
    status VARCHAR(50) NOT NULL DEFAULT 'SUCCESS',
    details_json JSONB, -- Tuyệt đối không chứa PII dạng rõ
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL
);

-- Index tra cứu kiểm toán theo thời gian và đối tượng
CREATE INDEX IF NOT EXISTS idx_audit_log_actor ON ees_audit_logs (actor_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_audit_log_target ON ees_audit_logs (target_entity_type, target_entity_id);
CREATE INDEX IF NOT EXISTS idx_audit_log_action ON ees_audit_logs (action_type, created_at DESC);

