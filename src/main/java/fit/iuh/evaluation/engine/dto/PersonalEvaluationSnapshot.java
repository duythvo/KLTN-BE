package fit.iuh.evaluation.engine.dto;

import fit.iuh.evaluation.engine.enums.AnnualEvaluationRating;
import fit.iuh.evaluation.engine.enums.DisciplineSeverity;
import fit.iuh.evaluation.engine.enums.MonthlyRatingGrade;

import java.util.List;

/**
 * Snapshot dữ liệu đầu vào của một cá nhân phục vụ chạy Eligibility Engine.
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
        int workingMonths
) {
    public static Builder builder() {
        return new Builder();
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

        public PersonalEvaluationSnapshot build() {
            return new PersonalEvaluationSnapshot(
                    staffId, fullName, annualRating, monthlyRatings, maxDisciplineSeverity,
                    isFacultyMember, teachingQuotaMet, nckhQuotaMet, hasApprovedInnovation, workingMonths
            );
        }
    }
}

