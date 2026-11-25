package fit.iuh.evaluation.history;

/**
 * Mã chuẩn của một dòng lịch sử thi đua. Dùng mã thay cho chữ tự do để hệ thống tính toán được
 * (ví dụ: số lần liên tiếp đạt CSTĐCS). {@link #OTHER} giữ nguyên nội dung cán bộ nhập.
 */
public enum AchievementCode {
    // Xếp loại chất lượng năm học (cá nhân và đơn vị)
    HOAN_THANH_XUAT_SAC_NHIEM_VU(AchievementRecord.Kind.RATING, Scope.BOTH, "Hoàn thành xuất sắc nhiệm vụ"),
    HOAN_THANH_TOT_NHIEM_VU(AchievementRecord.Kind.RATING, Scope.BOTH, "Hoàn thành tốt nhiệm vụ"),
    HOAN_THANH_NHIEM_VU(AchievementRecord.Kind.RATING, Scope.BOTH, "Hoàn thành nhiệm vụ"),
    KHONG_HOAN_THANH_NHIEM_VU(AchievementRecord.Kind.RATING, Scope.BOTH, "Không hoàn thành nhiệm vụ"),

    // Danh hiệu thi đua cá nhân
    LAO_DONG_TIEN_TIEN(AchievementRecord.Kind.TITLE, Scope.PERSON, "Lao động tiên tiến"),
    CHIEN_SI_THI_DUA_CO_SO(AchievementRecord.Kind.TITLE, Scope.PERSON, "Chiến sĩ thi đua cơ sở"),
    CHIEN_SI_THI_DUA_BO(AchievementRecord.Kind.TITLE, Scope.PERSON, "Chiến sĩ thi đua Bộ Công Thương"),
    CHIEN_SI_THI_DUA_TOAN_QUOC(AchievementRecord.Kind.TITLE, Scope.PERSON, "Chiến sĩ thi đua toàn quốc"),

    // Danh hiệu thi đua tập thể
    TAP_THE_LAO_DONG_TIEN_TIEN(AchievementRecord.Kind.TITLE, Scope.UNIT, "Tập thể Lao động tiên tiến"),
    TAP_THE_LAO_DONG_XUAT_SAC(AchievementRecord.Kind.TITLE, Scope.UNIT, "Tập thể Lao động xuất sắc"),

    // Hình thức khen thưởng (cá nhân và đơn vị)
    GIAY_KHEN_HIEU_TRUONG(AchievementRecord.Kind.AWARD, Scope.BOTH, "Giấy khen của Hiệu trưởng"),
    BANG_KHEN_BO(AchievementRecord.Kind.AWARD, Scope.BOTH, "Bằng khen của Bộ trưởng Bộ Công Thương"),
    BANG_KHEN_THU_TUONG(AchievementRecord.Kind.AWARD, Scope.BOTH, "Bằng khen của Thủ tướng Chính phủ"),
    HUAN_CHUONG_LAO_DONG(AchievementRecord.Kind.AWARD, Scope.BOTH, "Huân chương Lao động"),
    KY_NIEM_CHUONG(AchievementRecord.Kind.AWARD, Scope.PERSON, "Kỷ niệm chương"),

    /** Nội dung khác — dùng chữ tự do trong {@code content}. Hợp lệ với mọi loại và đối tượng. */
    OTHER(null, Scope.BOTH, null);

    public enum Scope { PERSON, UNIT, BOTH }

    private final AchievementRecord.Kind kind;
    private final Scope scope;
    private final String label;

    AchievementCode(AchievementRecord.Kind kind, Scope scope, String label) {
        this.kind = kind;
        this.scope = scope;
        this.label = label;
    }

    public AchievementRecord.Kind getKind() { return kind; }
    public String getLabel() { return label; }

    /**
     * Có tính là đạt Lao động tiên tiến không: CSTĐCS chỉ xét cho người đạt LĐTT nên đã gồm LĐTT. Lịch sử chỉ ghi danh hiệu cao nhất
     * của năm — quy tắc nào cần "đạt LĐTT" (vd. N năm liên tục) phải dùng hàm này, không đếm riêng dòng LĐTT.
     */
    public boolean countsAsLdtt() {
        return this == LAO_DONG_TIEN_TIEN || this == CHIEN_SI_THI_DUA_CO_SO;
    }

    /** Mã có dùng được cho loại dòng và đối tượng này không. */
    public boolean fits(AchievementRecord.Kind k, AchievementRecord.SubjectType subject) {
        boolean kindOk = this == OTHER || kind == k;
        boolean scopeOk = scope == Scope.BOTH
                || (scope == Scope.PERSON && subject == AchievementRecord.SubjectType.PERSON)
                || (scope == Scope.UNIT && subject == AchievementRecord.SubjectType.UNIT);
        return kindOk && scopeOk;
    }
}
