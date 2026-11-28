package fit.iuh.evaluation.voting.entity.enums;

/** Unit meeting rounds; a null kind is a school council (or legacy) session. */
public enum VoteSessionKind {
    /** Round 1: agree with each declared person's self rating (> 50% of ballots cast). */
    UNIT_RATING,
    /** Round 2: elect CSTĐCS — > 50%, xếp theo tỷ lệ, tối đa floor(LĐTT x 15%). */
    UNIT_CSTDCS,
    /** Bầu lại giữa những người bằng tỷ lệ ở suất cuối của vòng 2 (PHASE-12 H6). */
    UNIT_CSTDCS_TIE,
    /** PHASE-15: Hội đồng TĐKT trường bầu nhóm B (đạt > 50% ở khoa nhưng trượt suất 15%) cho suất thêm tới 20% LĐTT toàn trường. */
    SCHOOL_CSTDCS,
    /** Bầu lại giữa những người bằng tỷ lệ ở suất cuối của vòng Hội đồng trường. */
    SCHOOL_CSTDCS_TIE,
    /** GĐ3 Công bố: Hội đồng trường duyệt một khoa (mỗi khoa một phiên, department_id = khoa) — chỉ SchoolCouncilService xử lý. */
    SCHOOL_UNIT;

    public boolean school() { return this == SCHOOL_CSTDCS || this == SCHOOL_CSTDCS_TIE || this == SCHOOL_UNIT; }
}
