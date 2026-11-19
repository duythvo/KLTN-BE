package fit.iuh.evaluation.voting.entity.enums;

/** Unit meeting rounds; a null kind is a school council (or legacy) session. */
public enum VoteSessionKind {
    /** Round 1: agree with each declared person's self rating (> 50% of ballots cast). */
    UNIT_RATING,
    /** Round 2: elect CSTĐCS, top floor(LĐTT x 15%) by agree votes. */
    UNIT_CSTDCS
}
