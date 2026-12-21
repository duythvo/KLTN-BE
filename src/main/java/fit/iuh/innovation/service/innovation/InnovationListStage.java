package fit.iuh.innovation.service.innovation;

import fit.iuh.innovation.entity.enums.InnovationStatus;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Các tab của danh sách sáng kiến cấp Khoa và cấp Trường. Trong cùng phạm vi, các tab không giao
 * nhau và phủ mọi sáng kiến khác nháp, nên mỗi sáng kiến nằm đúng một tab của một trang. Bản nháp
 * chỉ tác giả thấy, không bao giờ xuất hiện ở đây.
 */
public enum InnovationListStage {
    // Danh sách Khoa
    FACULTY_PENDING(
            Scope.FACULTY,
            "khoa-pending",
            true,
            EnumSet.of(InnovationStatus.SUBMITTED, InnovationStatus.PENDING_KHOA_REVIEW)),
    FACULTY_FORWARDED(
            Scope.FACULTY,
            "forwarded",
            true,
            EnumSet.of(
                    InnovationStatus.KHOA_APPROVED,
                    InnovationStatus.PENDING_TRUONG_REVIEW,
                    InnovationStatus.TRUONG_APPROVED,
                    InnovationStatus.TRUONG_REJECTED,
                    InnovationStatus.FINAL_APPROVED)),
    FACULTY_REJECTED(
            Scope.FACULTY, "khoa-rejected", true, EnumSet.of(InnovationStatus.KHOA_REJECTED)),
    FACULTY_TRACKING(Scope.FACULTY, "tracking", false, nonDraft()),
    // Danh sách toàn trường
    SCHOOL_AT_FACULTY(
            Scope.SCHOOL,
            "khoa-stage",
            true,
            EnumSet.of(InnovationStatus.SUBMITTED, InnovationStatus.PENDING_KHOA_REVIEW)),
    SCHOOL_PENDING(
            Scope.SCHOOL,
            "truong-pending",
            true,
            EnumSet.of(InnovationStatus.KHOA_APPROVED, InnovationStatus.PENDING_TRUONG_REVIEW)),
    SCHOOL_AWAITING_PUBLICATION(
            Scope.SCHOOL,
            "awaiting-publication",
            true,
            EnumSet.of(InnovationStatus.TRUONG_APPROVED)),
    SCHOOL_RECOGNIZED(
            Scope.SCHOOL, "recognized", true, EnumSet.of(InnovationStatus.FINAL_APPROVED)),
    SCHOOL_REJECTED(
            Scope.SCHOOL,
            "rejected",
            true,
            EnumSet.of(InnovationStatus.KHOA_REJECTED, InnovationStatus.TRUONG_REJECTED)),
    SCHOOL_TRACKING(Scope.SCHOOL, "tracking", false, nonDraft());

    /** Phạm vi danh sách: cấp Khoa (khoa của người xem) hoặc cấp Trường. */
    public enum Scope {
        FACULTY,
        SCHOOL
    }

    private final Scope scope;
    private final String key;
    private final boolean scored;
    private final Set<InnovationStatus> statuses;

    InnovationListStage(Scope scope, String key, boolean scored, Set<InnovationStatus> statuses) {
        this.scope = scope;
        this.key = key;
        this.scored = scored;
        this.statuses = statuses;
    }

    /** Phạm vi của tab. */
    public Scope scope() {
        return scope;
    }

    /** Khóa tab dùng trên URL / API. */
    public String key() {
        return key;
    }

    /** true: chỉ sáng kiến có chấm điểm; false: chỉ sáng kiến "chỉ theo dõi". */
    public boolean scored() {
        return scored;
    }

    /** Các trạng thái thuộc tab. */
    public Set<InnovationStatus> statuses() {
        return statuses;
    }

    /** Sáng kiến (trạng thái, có chấm điểm) có thuộc tab này không. */
    public boolean contains(InnovationStatus status, boolean isScore) {
        return status != InnovationStatus.DRAFT && isScore == scored && statuses.contains(status);
    }

    /** Các tab của một phạm vi. */
    public static List<InnovationListStage> of(Scope scope) {
        return Arrays.stream(values()).filter(s -> s.scope == scope).toList();
    }

    /**
     * Tab theo khóa trong phạm vi.
     *
     * @throws AppException {@code INVALID_KEY} khi khóa không tồn tại
     */
    public static InnovationListStage of(Scope scope, String key) {
        return of(scope).stream()
                .filter(s -> s.key.equals(key))
                .findFirst()
                .orElseThrow(
                        () ->
                                new AppException(
                                        ErrorCode.INVALID_KEY,
                                        "Mục danh sách không hợp lệ: " + key));
    }

    /**
     * Trạng thái cần truy vấn: trạng thái của tab, thu hẹp theo bộ lọc nếu có. Bộ lọc có thể gồm
     * nhiều trạng thái cách nhau dấu phẩy (một nhãn trên giao diện có thể ứng với hai trạng thái,
     * vd. "Chờ Trường duyệt").
     */
    public List<InnovationStatus> query(String status) {
        if (status == null || status.isBlank()) return List.copyOf(statuses);
        return Arrays.stream(status.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(
                        s -> {
                            try {
                                return InnovationStatus.valueOf(s);
                            } catch (IllegalArgumentException e) {
                                throw new AppException(
                                        ErrorCode.INVALID_KEY, "Trạng thái không hợp lệ: " + s);
                            }
                        })
                .filter(statuses::contains)
                .distinct()
                .toList();
    }

    private static Set<InnovationStatus> nonDraft() {
        return EnumSet.complementOf(EnumSet.of(InnovationStatus.DRAFT));
    }
}
