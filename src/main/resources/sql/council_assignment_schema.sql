-- ============================================================================
-- SCRIPT TẠO BẢNG VÀ INDEX TỐI ƯU CHO MODULE HỘI ĐỒNG THẨM ĐỊNH & PHÂN CÔNG SÁNG KIẾN
-- ============================================================================

-- 1. BẢNG HỘI ĐỒNG THẨM ĐỊNH (councils)
CREATE TABLE IF NOT EXISTS councils (
    council_id VARCHAR(36) PRIMARY KEY,
    code VARCHAR(50) NOT NULL UNIQUE,
    name VARCHAR(255) NOT NULL,
    finish_at TIMESTAMP,
    review_council_level VARCHAR(50) NOT NULL, -- Enum: KHOA, TRUONG
    status VARCHAR(50) NOT NULL DEFAULT 'NEW',  -- Enum: NEW, IN_PROGRESS, COMPLETED, CANCELLED
    department_id VARCHAR(36),
    round_id VARCHAR(36),
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    created_by VARCHAR(100),
    updated_by VARCHAR(100),
    version BIGINT, -- optimistic locking (@Version) - GĐ3
    CONSTRAINT fk_council_department FOREIGN KEY (department_id) REFERENCES departments(department_id) ON DELETE SET NULL,
    CONSTRAINT fk_council_round FOREIGN KEY (round_id) REFERENCES innovation_rounds(id) ON DELETE SET NULL
);

-- 2. BẢNG THÀNH VIÊN HỘI ĐỒNG (council_member)
CREATE TABLE IF NOT EXISTS council_member (
    council_member_id VARCHAR(36) PRIMARY KEY,
    council_id VARCHAR(36) NOT NULL,
    user_id VARCHAR(36) NOT NULL,
    role VARCHAR(50) NOT NULL, -- Enum: CHU_TICH, THU_KY, UY_VIEN
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    -- Một người chỉ thuộc 1 lần trong 1 hội đồng (chống trùng lặp dữ liệu - GĐ3)
    CONSTRAINT uk_council_member_user UNIQUE (council_id, user_id),
    CONSTRAINT fk_council_member_council FOREIGN KEY (council_id) REFERENCES councils(council_id) ON DELETE CASCADE,
    CONSTRAINT fk_council_member_user FOREIGN KEY (user_id) REFERENCES users(user_id) ON DELETE CASCADE
);

-- 3. BẢNG PHÂN CÔNG SÁNG KIẾN VÀO HỘI ĐỒNG (council_innovations)
CREATE TABLE IF NOT EXISTS council_innovations (
    id VARCHAR(36) PRIMARY KEY,
    council_id VARCHAR(36) NOT NULL,
    innovation_id VARCHAR(36) NOT NULL,
    assigned_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    assigned_by VARCHAR(100),
    CONSTRAINT uk_council_innovation UNIQUE (council_id, innovation_id),
    CONSTRAINT fk_council_innovation_council FOREIGN KEY (council_id) REFERENCES councils(council_id) ON DELETE CASCADE,
    CONSTRAINT fk_council_innovation_innovation FOREIGN KEY (innovation_id) REFERENCES innovations(id) ON DELETE CASCADE
);

-- 4. BẢNG PHIẾU CHẤM ĐIỂM CỦA THÀNH VIÊN HỘI ĐỒNG (review_score)
--    Lưu ý: cột content trước đây từng bị typo thành "cotent" → đã sửa qua
--    migration_council_stage3.sql.
CREATE TABLE IF NOT EXISTS review_score (
    review_score_id VARCHAR(36) PRIMARY KEY,
    content JSONB,
    score_level VARCHAR(255),
    actual_score INTEGER,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    created_by VARCHAR(100),
    updated_by VARCHAR(100),
    innovation_id VARCHAR(36),
    innovation_decision_id VARCHAR(36),
    council_member_id VARCHAR(36),
    -- Một thành viên chỉ chấm 1 lần cho 1 sáng kiến (chống trùng phiếu - GĐ3)
    CONSTRAINT uk_review_score_member_innovation UNIQUE (council_member_id, innovation_id),
    CONSTRAINT fk_review_score_council_member FOREIGN KEY (council_member_id)
        REFERENCES council_member (council_member_id) ON DELETE CASCADE
);

-- ============================================================================
-- INDEX TỐI ƯU TRUY VẤN HIỆU NĂNG CAO (COMPOSITE INDEXES)
-- ============================================================================

-- Composite Index phục vụ tìm kiếm hội đồng theo đợt, đơn vị và cấp hội đồng
CREATE INDEX IF NOT EXISTS idx_council_round_dept 
ON councils (round_id, department_id, review_council_level);

-- Index tra cứu mã hội đồng
CREATE INDEX IF NOT EXISTS idx_council_code 
ON councils (code);

-- Composite Index phục vụ tra cứu sáng kiến thuộc hội đồng
CREATE INDEX IF NOT EXISTS idx_council_innovation 
ON council_innovations (council_id, innovation_id);

-- Composite Index phục vụ tra cứu hội đồng của người dùng (My Councils)
CREATE INDEX IF NOT EXISTS idx_council_member_user 
ON council_member (council_id, user_id);

-- Composite Index phục vụ tra cứu phiếu chấm theo thành viên + sáng kiến
CREATE INDEX IF NOT EXISTS idx_review_score_member_innovation 
ON review_score (council_member_id, innovation_id);
