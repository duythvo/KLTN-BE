-- ==============================================================================
-- Migration V1_5: Hội đồng cấp Trường - Thẩm định, Bỏ phiếu giấy & Ban hành Quyết định (Phase 4)
-- Tuân thủ Công văn 882/ĐHCN-TCHC và ADR-011:
--   - ees_council_reviews: Thẩm định cuốn chiếu hồ sơ đơn vị của TC-HC / Thường trực Hội đồng
--   - ees_paper_ballot_results: Nhập kết quả bỏ phiếu giấy (Paper Ballot Fallback)
--   - ees_emulation_decisions: Ban hành Quyết định khen thưởng chính thức kèm file scan
-- ==============================================================================

-- 1. Bảng Thẩm định cuốn chiếu hồ sơ thi đua cấp Trường
CREATE TABLE IF NOT EXISTS ees_council_reviews (
    id VARCHAR(36) PRIMARY KEY,
    dossier_id VARCHAR(36) NOT NULL REFERENCES ees_emulation_dossiers(id) ON DELETE CASCADE,
    period_id VARCHAR(36) NOT NULL REFERENCES ees_evaluation_periods(id) ON DELETE CASCADE,
    department_id VARCHAR(36) NOT NULL REFERENCES departments(department_id) ON DELETE CASCADE,
    reviewer_id VARCHAR(36),
    reviewer_name VARCHAR(255),
    review_status VARCHAR(32) NOT NULL DEFAULT 'PENDING',
    comments TEXT,
    is_exception_accepted BOOLEAN NOT NULL DEFAULT FALSE,
    exception_reason TEXT,
    reviewed_at TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by VARCHAR(36),
    updated_by VARCHAR(36)
);

CREATE INDEX IF NOT EXISTS idx_ees_council_reviews_dossier ON ees_council_reviews(dossier_id);
CREATE INDEX IF NOT EXISTS idx_ees_council_reviews_period ON ees_council_reviews(period_id);
CREATE INDEX IF NOT EXISTS idx_ees_council_reviews_dept ON ees_council_reviews(department_id);
CREATE INDEX IF NOT EXISTS idx_ees_council_reviews_status ON ees_council_reviews(review_status);

-- 2. Bảng Kết quả bỏ phiếu giấy của Hội đồng Trường (Paper Ballot Fallback)
CREATE TABLE IF NOT EXISTS ees_paper_ballot_results (
    id VARCHAR(36) PRIMARY KEY,
    period_id VARCHAR(36) NOT NULL REFERENCES ees_evaluation_periods(id) ON DELETE CASCADE,
    nomination_id VARCHAR(36) REFERENCES ees_emulation_nominations(id) ON DELETE CASCADE,
    user_id VARCHAR(36) REFERENCES users(user_id) ON DELETE SET NULL,
    department_id VARCHAR(36) REFERENCES departments(department_id) ON DELETE SET NULL,
    nominee_name VARCHAR(255) NOT NULL,
    award_title VARCHAR(64) NOT NULL,
    total_votes INT NOT NULL DEFAULT 0,
    agree_votes INT NOT NULL DEFAULT 0,
    disagree_votes INT NOT NULL DEFAULT 0,
    vote_ratio DOUBLE PRECISION DEFAULT 0.0,
    is_passed BOOLEAN NOT NULL DEFAULT TRUE,
    ballot_scan_url VARCHAR(512),
    meeting_date DATE,
    note TEXT,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by VARCHAR(36)
);

CREATE INDEX IF NOT EXISTS idx_ees_ballots_period ON ees_paper_ballot_results(period_id);
CREATE INDEX IF NOT EXISTS idx_ees_ballots_nomination ON ees_paper_ballot_results(nomination_id);
CREATE INDEX IF NOT EXISTS idx_ees_ballots_user ON ees_paper_ballot_results(user_id);

-- 3. Bảng Quyết định công nhận danh hiệu thi đua toàn trường
CREATE TABLE IF NOT EXISTS ees_emulation_decisions (
    id VARCHAR(36) PRIMARY KEY,
    period_id VARCHAR(36) NOT NULL REFERENCES ees_evaluation_periods(id) ON DELETE CASCADE,
    decision_number VARCHAR(100) NOT NULL,
    sign_date DATE NOT NULL,
    signer_name VARCHAR(255) NOT NULL,
    signer_title VARCHAR(255) DEFAULT 'Hiệu trưởng',
    document_url VARCHAR(512),
    summary TEXT,
    total_ldtt_count INT DEFAULT 0,
    total_cstdcs_count INT DEFAULT 0,
    total_collective_count INT DEFAULT 0,
    status VARCHAR(32) NOT NULL DEFAULT 'ISSUED',
    issued_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by VARCHAR(36),
    updated_by VARCHAR(36),
    CONSTRAINT uq_ees_emul_decision_period UNIQUE (period_id)
);

CREATE INDEX IF NOT EXISTS idx_ees_decisions_period ON ees_emulation_decisions(period_id);
CREATE INDEX IF NOT EXISTS idx_ees_decisions_number ON ees_emulation_decisions(decision_number);
