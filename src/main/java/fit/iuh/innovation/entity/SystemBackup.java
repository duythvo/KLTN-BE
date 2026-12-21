package fit.iuh.innovation.entity;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.*;

@Entity
@Getter
@Setter
@NoArgsConstructor
public class SystemBackup {
    public enum Type {
        DATABASE,
        STORAGE,
        FULL
    }

    public enum Status {
        IN_PROGRESS,
        COMPLETED,
        FAILED
    }

    @Id private String id;

    @Enumerated(EnumType.STRING)
    private Type type;

    @Enumerated(EnumType.STRING)
    private Status status;

    private String name;
    private long sizeBytes;
    private String sha256;
    private String createdBy;
    private Instant createdAt;

    @Column(length = 500)
    private String description;

    private String error;
}
