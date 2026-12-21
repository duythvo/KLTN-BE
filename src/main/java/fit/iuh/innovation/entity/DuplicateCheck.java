package fit.iuh.innovation.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;
import lombok.Getter;
import lombok.Setter;

/** Kết quả AI kiểm tra trùng mới nhất của một sáng kiến (tham khảo, không chặn nghiệp vụ). */
@Getter
@Setter
@Entity
@Table(name = "innovation_duplicate_checks")
public class DuplicateCheck {
    public enum Status {
        PENDING,
        DONE,
        /** OpenAI lỗi: danh sách tìm theo đoạn chữ trùng; lượt đêm tìm lại bằng AI. */
        TEXT_ONLY,
        FAILED,
        LIMITED
    }

    @Id
    @Column(name = "innovation_id")
    String innovationId;

    @Enumerated(EnumType.STRING)
    Status status;

    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
    @Column(name = "result_json", columnDefinition = "jsonb")
    String resultJson;

    String error;

    @Column(name = "check_day")
    LocalDate checkDay;

    @Column(name = "check_count")
    int checkCount;

    @Column(name = "checked_at")
    Instant checkedAt;
}
