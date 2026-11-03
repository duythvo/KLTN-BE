package fit.iuh.evaluation.engine.enums;

public enum AwardTitle {
    TITLE_LDTT_CN("Lao động tiên tiến (Cá nhân)"),
    TITLE_CSTDCS("Chiến sĩ thi đua cơ sở"),
    TITLE_LDTT_TT("Tập thể Lao động tiên tiến"),
    TITLE_LDXS_TT("Tập thể Lao động xuất sắc");

    private final String displayName;

    AwardTitle(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}

