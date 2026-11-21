package fit.iuh.evaluation.engine.dto;

import fit.iuh.evaluation.engine.enums.AnnualEvaluationRating;
import fit.iuh.evaluation.engine.enums.DisciplineSeverity;
import fit.iuh.evaluation.engine.enums.MonthlyRatingGrade;

import java.util.List;

/**
 * Snapshot dữ liệu đầu vào của một cá nhân phục vụ chạy Eligibility Engine.
 *
 * @param monthlyRatings  kết quả bình xét các tháng đã có dữ liệu trong năm học
 * @param workingMonths   số tháng thuộc thời gian làm việc trong năm học (không trừ tháng nghỉ thai sản)
 * @param missingMonths   số tháng thuộc thời gian làm việc nhưng chưa có kết quả bình xét
 * @param newHire         cá nhân mới tuyển dụng trong năm học (ngày tuyển dụng sau ngày bắt đầu năm học)
 */
public record PersonalEvaluationSnapshot(
        String staffId,
        String fullName,
        AnnualEvaluationRating annualRating,
        List<MonthlyRatingGrade> monthlyRatings,
        DisciplineSeverity maxDisciplineSeverity,
        boolean isFacultyMember,
        boolean teachingQuotaMet,
        boolean nckhQuotaMet,
        boolean hasApprovedInnovation,
        int workingMonths,
        int missingMonths,
        boolean newHire
) {
    public static Builder builder() {
        return new Builder();
    }

    /** Bản sao với mức xếp loại năm khác (dùng khi cán bộ đang thay đổi mức tự xếp loại trên form). */
    public PersonalEvaluationSnapshot withAnnualRating(AnnualEvaluationRating rating) {
        return new PersonalEvaluationSnapshot(staffId, fullName, rating, monthlyRatings, maxDisciplineSeverity,
                isFacultyMember, teachingQuotaMet, nckhQuotaMet, hasApprovedInnovation,
                workingMonths, missingMonths, newHire);
    }

    public static class Builder {
        private String staffId;
        private String fullName;
        private AnnualEvaluationRating annualRating = AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU;
        private List<MonthlyRatingGrade> monthlyRatings = List.of();
        private DisciplineSeverity maxDisciplineSeverity = DisciplineSeverity.NONE;
        private boolean isFacultyMember = false;
        private boolean teachingQuotaMet = true;
        private boolean nckhQuotaMet = true;
        private boolean hasApprovedInnovation = false;
        private int workingMonths = 12;
        private int missingMonths = 0;
        private boolean newHire = false;

        public Builder staffId(String staffId) { this.staffId = staffId; return this; }
        public Builder fullName(String fullName) { this.fullName = fullName; return this; }
        public Builder annualRating(AnnualEvaluationRating annualRating) { this.annualRating = annualRating; return this; }
        public Builder monthlyRatings(List<MonthlyRatingGrade> monthlyRatings) { this.monthlyRatings = monthlyRatings; return this; }
        public Builder maxDisciplineSeverity(DisciplineSeverity maxDisciplineSeverity) { this.maxDisciplineSeverity = maxDisciplineSeverity; return this; }
        public Builder isFacultyMember(boolean isFacultyMember) { this.isFacultyMember = isFacultyMember; return this; }
        public Builder teachingQuotaMet(boolean teachingQuotaMet) { this.teachingQuotaMet = teachingQuotaMet; return this; }
        public Builder nckhQuotaMet(boolean nckhQuotaMet) { this.nckhQuotaMet = nckhQuotaMet; return this; }
        public Builder hasApprovedInnovation(boolean hasApprovedInnovation) { this.hasApprovedInnovation = hasApprovedInnovation; return this; }
        public Builder workingMonths(int workingMonths) { this.workingMonths = workingMonths; return this; }
        public Builder missingMonths(int missingMonths) { this.missingMonths = missingMonths; return this; }
        public Builder newHire(boolean newHire) { this.newHire = newHire; return this; }

        public PersonalEvaluationSnapshot build() {
            return new PersonalEvaluationSnapshot(
                    staffId, fullName, annualRating, monthlyRatings, maxDisciplineSeverity,
                    isFacultyMember, teachingQuotaMet, nckhQuotaMet, hasApprovedInnovation,
                    workingMonths, missingMonths, newHire
            );
        }
    }
}
