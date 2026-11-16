CREATE UNIQUE INDEX IF NOT EXISTS uk_school_review_vote
    ON reviews (council_member_id, innovation_id)
    WHERE score_level IN ('SCHOOL_APPROVE', 'SCHOOL_REJECT');
