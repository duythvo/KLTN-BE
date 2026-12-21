package fit.iuh.innovation.service.innovation;

import fit.iuh.innovation.entity.enums.InnovationStatus;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * The tabs of the faculty and school innovation lists. Within one scope the tabs are disjoint and
 * together cover every non-draft innovation, so an innovation is listed in exactly one tab of a
 * page. Drafts are private to their author and never listed here.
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

    public Scope scope() {
        return scope;
    }

    public String key() {
        return key;
    }

    /** true: only innovations that are scored; false: only "tracking only" innovations. */
    public boolean scored() {
        return scored;
    }

    public Set<InnovationStatus> statuses() {
        return statuses;
    }

    public boolean contains(InnovationStatus status, boolean isScore) {
        return status != InnovationStatus.DRAFT && isScore == scored && statuses.contains(status);
    }

    public static List<InnovationListStage> of(Scope scope) {
        return Arrays.stream(values()).filter(s -> s.scope == scope).toList();
    }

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
     * Statuses to query: the stage's statuses, narrowed by a status filter when one is given. The
     * filter may list several statuses separated by commas (one UI label can cover two statuses,
     * e.g. "Chờ Trường duyệt").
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
