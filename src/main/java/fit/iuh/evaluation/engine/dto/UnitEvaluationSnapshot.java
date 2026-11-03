package fit.iuh.evaluation.engine.dto;

import fit.iuh.evaluation.engine.enums.DisciplineSeverity;

/**
 * Snapshot dữ liệu đầu vào của một đơn vị (khoa/phòng/viện) phục vụ chạy Eligibility Engine.
 */
public record UnitEvaluationSnapshot(
        String unitId,
        String unitName,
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
        private int totalStaffCount;
        private int completedTaskStaffCount;
        private int ldttStaffCount;
        private int cstdcsStaffCount;
        private DisciplineSeverity maxStaffDisciplineSeverity = DisciplineSeverity.NONE;

        public Builder unitId(String unitId) { this.unitId = unitId; return this; }
        public Builder unitName(String unitName) { this.unitName = unitName; return this; }
        public Builder totalStaffCount(int totalStaffCount) { this.totalStaffCount = totalStaffCount; return this; }
        public Builder completedTaskStaffCount(int completedTaskStaffCount) { this.completedTaskStaffCount = completedTaskStaffCount; return this; }
        public Builder ldttStaffCount(int ldttStaffCount) { this.ldttStaffCount = ldttStaffCount; return this; }
        public Builder cstdcsStaffCount(int cstdcsStaffCount) { this.cstdcsStaffCount = cstdcsStaffCount; return this; }
        public Builder maxStaffDisciplineSeverity(DisciplineSeverity maxStaffDisciplineSeverity) { this.maxStaffDisciplineSeverity = maxStaffDisciplineSeverity; return this; }

        public UnitEvaluationSnapshot build() {
            return new UnitEvaluationSnapshot(
                    unitId, unitName, totalStaffCount, completedTaskStaffCount,
                    ldttStaffCount, cstdcsStaffCount, maxStaffDisciplineSeverity
            );
        }
    }
}

