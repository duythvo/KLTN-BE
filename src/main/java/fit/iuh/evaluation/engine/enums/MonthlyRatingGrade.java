package fit.iuh.evaluation.engine.enums;

public enum MonthlyRatingGrade {
    A(4),
    B(3),
    C(2),
    D(1),
    KHONG_XEP_LOAI(0),
    NGHI_THAI_SAN(0),
    NGHI_OM(0);

    private final int level;

    MonthlyRatingGrade(int level) {
        this.level = level;
    }

    public int getLevel() {
        return level;
    }

    public boolean isBetterThanOrEqualTo(MonthlyRatingGrade other) {
        if (other == null) return true;
        return this.level >= other.level;
    }
}
