package fit.iuh.evaluation.engine.dto;

import fit.iuh.evaluation.engine.enums.AnnualEvaluationRating;
import fit.iuh.evaluation.engine.enums.DisciplineSeverity;

/**
 * Snapshot dữ liệu đầu vào của một đơn vị (khoa/phòng/viện) phục vụ chạy Eligibility Engine.
 *
 * @param unitRating               mức độ hoàn thành nhiệm vụ của đơn vị (kết quả thẩm định nếu có, nếu chưa thì mức đơn vị đề xuất); null nếu chưa có
 * @param completedTaskStaffCount  số cá nhân xếp loại từ Hoàn thành nhiệm vụ trở lên
 * @param ldttStaffCount           số cá nhân đạt Lao động tiên tiến (theo kết quả engine cá nhân)
 * @param cstdcsStaffCount         số cá nhân đạt Chiến sĩ thi đua cơ sở (theo kết quả engine cá nhân)
 */
public record UnitEvaluationSnapshot(
        String unitId,
        String unitName,
        AnnualEvaluationRating unitRating,
        int totalStaffCount,
        int completedTaskStaffCount,
        int ldttStaffCount,
        int cstdcsStaffCount,
        DisciplineSeverity maxStaffDisciplineSeverity
) {
    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private String unitId;
        private String unitName;
        private AnnualEvaluationRating unitRating;
        private int totalStaffCount;
        private int completedTaskStaffCount;
        private int ldttStaffCount;
        private int cstdcsStaffCount;
        private DisciplineSeverity maxStaffDisciplineSeverity = DisciplineSeverity.NONE;

        public Builder unitId(String unitId) { this.unitId = unitId; return this; }
        public Builder unitName(String unitName) { this.unitName = unitName; return this; }
        public Builder unitRating(AnnualEvaluationRating unitRating) { this.unitRating = unitRating; return this; }
        public Builder totalStaffCount(int totalStaffCount) { this.totalStaffCount = totalStaffCount; return this; }
        public Builder completedTaskStaffCount(int completedTaskStaffCount) { this.completedTaskStaffCount = completedTaskStaffCount; return this; }
        public Builder ldttStaffCount(int ldttStaffCount) { this.ldttStaffCount = ldttStaffCount; return this; }
        public Builder cstdcsStaffCount(int cstdcsStaffCount) { this.cstdcsStaffCount = cstdcsStaffCount; return this; }
        public Builder maxStaffDisciplineSeverity(DisciplineSeverity maxStaffDisciplineSeverity) { this.maxStaffDisciplineSeverity = maxStaffDisciplineSeverity; return this; }

        public UnitEvaluationSnapshot build() {
            return new UnitEvaluationSnapshot(
                    unitId, unitName, unitRating, totalStaffCount, completedTaskStaffCount,
                    ldttStaffCount, cstdcsStaffCount, maxStaffDisciplineSeverity
            );
        }
    }
}
