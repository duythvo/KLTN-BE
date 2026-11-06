package fit.iuh.evaluation.seniority.entity.enums;

public enum ServicePeriodType {
    WORKING,                 // Đang làm việc tích lũy thâm niên
    UNPAID_LEAVE,            // Nghỉ không hưởng lương (trừ thâm niên)
    DISCIPLINARY_SUSPENSION, // Tạm đình chỉ / Kỷ luật (trừ thâm niên)
    MATERNITY_LEAVE,         // Nghỉ thai sản (vẫn tính thâm niên theo Luật BHXH)
    STUDY_ABROAD             // Đi học, nâng cao chuyên môn (vẫn tính thâm niên)
}

