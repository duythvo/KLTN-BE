package fit.iuh.evaluation.engine.enums;

public enum DisciplineSeverity {
    NONE(0),
    REPRIMAND(1),   // Khiển trách
    WARNING(2),     // Cảnh cáo
    DEMOTION(3),    // Cách chức / Giáng chức
    DISMISSAL(4);   // Buộc thôi việc / Khai trừ

    private final int level;

    DisciplineSeverity(int level) {
        this.level = level;
    }

    public int getLevel() {
        return level;
    }

    public boolean isWorseThanOrEqualTo(DisciplineSeverity other) {
        return this.level >= other.level;
    }
}

