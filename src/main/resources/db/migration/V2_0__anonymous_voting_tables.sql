-- =============================================================================
-- Migration V2_0: Anonymous Electronic Voting Schema (Phase 6 - ADR-010)
-- Implements separation of VoteParticipation and Ballot tables.
-- =============================================================================

CREATE TABLE IF NOT EXISTS ees_vote_sessions (
    id VARCHAR(36) PRIMARY KEY,
    period_id VARCHAR(36) NOT NULL,
    title VARCHAR(255) NOT NULL,
    academic_year VARCHAR(20),
    status VARCHAR(50) NOT NULL DEFAULT 'CREATED', -- CREATED, OPENED, CLOSED, PUBLISHED
    total_eligible_voters INT DEFAULT 0,
    total_participated_voters INT DEFAULT 0,
    passing_ratio NUMERIC(5, 2) DEFAULT 84.00, -- Điều 13 NĐ 98/2023/NĐ-CP (>= 84%)
    created_by VARCHAR(100),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    opened_at TIMESTAMP,
    closed_at TIMESTAMP,
    published_at TIMESTAMP,
    note TEXT
);

CREATE TABLE IF NOT EXISTS ees_vote_candidates (
    id VARCHAR(36) PRIMARY KEY,
    session_id VARCHAR(36) NOT NULL REFERENCES ees_vote_sessions(id) ON DELETE CASCADE,
    nomination_id VARCHAR(36),
    nominee_id VARCHAR(100) NOT NULL,
    nominee_name VARCHAR(255) NOT NULL,
    department_id VARCHAR(36),
    department_name VARCHAR(255),
    award_title VARCHAR(100) NOT NULL DEFAULT 'CHIEN_SI_THI_DUA_CO_SO',
    agree_votes INT DEFAULT 0,
    disagree_votes INT DEFAULT 0,
    abstain_votes INT DEFAULT 0,
    vote_ratio NUMERIC(5, 2) DEFAULT 0.00,
    is_passed BOOLEAN DEFAULT FALSE,
    order_index INT DEFAULT 0
);

CREATE TABLE IF NOT EXISTS ees_vote_participations (
    id VARCHAR(36) PRIMARY KEY,
    session_id VARCHAR(36) NOT NULL REFERENCES ees_vote_sessions(id) ON DELETE CASCADE,
    voter_id VARCHAR(100) NOT NULL,
    voter_name VARCHAR(255),
    voted_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_vote_session_voter UNIQUE (session_id, voter_id)
);

CREATE TABLE IF NOT EXISTS ees_ballots (
    id VARCHAR(36) PRIMARY KEY,
    session_id VARCHAR(36) NOT NULL REFERENCES ees_vote_sessions(id) ON DELETE CASCADE,
    candidate_id VARCHAR(36) NOT NULL REFERENCES ees_vote_candidates(id) ON DELETE CASCADE,
    nominee_id VARCHAR(100) NOT NULL,
    vote_choice VARCHAR(20) NOT NULL -- AGREE, DISAGREE, ABSTAIN
    -- STRICTLY NO voter_id and NO created_at timestamp to prevent Timing/Correlation attacks (ADR-010)
);

CREATE INDEX IF NOT EXISTS idx_vote_session_period ON ees_vote_sessions(period_id);
CREATE INDEX IF NOT EXISTS idx_vote_candidates_session ON ees_vote_candidates(session_id);
CREATE INDEX IF NOT EXISTS idx_ballots_session ON ees_ballots(session_id);
CREATE INDEX IF NOT EXISTS idx_ballots_candidate ON ees_ballots(candidate_id);

