package fit.iuh.innovation.service.council.impl;

import fit.iuh.innovation.dto.request.innovation.SchoolDecisionRequest;
import fit.iuh.innovation.dto.response.council.*;
import fit.iuh.innovation.entity.*;
import fit.iuh.innovation.entity.enums.*;
import fit.iuh.innovation.repository.AdminAuditRepository;
import fit.iuh.innovation.repository.council.*;
import fit.iuh.innovation.repository.innovation.InnovationRepository;
import fit.iuh.innovation.service.council.SchoolVotingService;
import fit.iuh.innovation.service.council.support.CouncilSchedule;
import fit.iuh.innovation.service.council.support.CouncilScoringRules;
import fit.iuh.shared.constant.PredefinedRole;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.*;
import fit.iuh.shared.repository.user.UserRepository;
import java.util.*;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cài đặt {@link SchoolVotingService}: phiếu lưu trong bảng review với {@code scoreLevel} là {@code
 * SCHOOL_APPROVE}/{@code SCHOOL_REJECT}.
 */
@Service
@RequiredArgsConstructor
public class SchoolVotingServiceImpl implements SchoolVotingService {
    private final CouncilRepository councils;
    private final CouncilInnovationRepository assignments;
    private final InnovationRepository innovations;
    private final SchoolVoteRepository votes;
    private final UserRepository users;
    private final AdminAuditRepository audit;

    @Transactional(readOnly = true)
    public SchoolVoteSummary summary(String councilId, String innovationId) {
        Council council =
                councils.findDetailById(councilId)
                        .orElseThrow(() -> new AppException(ErrorCode.COUNCIL_NOT_EXISTED));
        User viewer = viewer();
        boolean member =
                council.getCouncilMembers().stream()
                        .anyMatch(m -> Objects.equals(m.getUser().getId(), viewer.getId()));
        boolean manager =
                fit.iuh.shared.security.CurrentRoles.has(PredefinedRole.QUAN_TRI_VIEN_QLKH_HTQT);
        if (!member && !manager) throw new AppException(ErrorCode.UNAUTHORIZED);
        Innovation innovation = assigned(council, innovationId);
        return summarize(council, innovation, viewer, votes.findVotes(councilId, innovationId));
    }

    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(
            value = {"councils", "innovations", "innovation"},
            allEntries = true)
    public SchoolVoteSummary vote(
            String councilId, String innovationId, SchoolDecisionRequest request) {
        // Khóa bản ghi hội đồng: bỏ phiếu và sửa thành viên không chạy chồng lên nhau.
        Council council =
                councils.lockById(councilId)
                        .orElseThrow(() -> new AppException(ErrorCode.COUNCIL_NOT_EXISTED));
        Innovation innovation = assigned(council, innovationId);
        if (!legacyVoting(council))
            throw new AppException(
                    ErrorCode.INVALID_INNOVATION_STATUS,
                    "Hội đồng Trường chấm điểm theo bộ tiêu chí, không bỏ phiếu.");
        User actor = viewer();
        List<Review> existing = votes.findVotes(councilId, innovationId);
        SchoolVoteSummary before = summarize(council, innovation, actor, existing);
        if (!before.canVote())
            throw new AppException(ErrorCode.INVALID_INNOVATION_STATUS, before.blockedReason());
        String reason = request.reason() == null ? "" : request.reason().trim();
        if (request.approved() == null
                || reason.length() > 10000
                || !request.approved() && reason.isEmpty())
            throw new AppException(
                    ErrorCode.INVALID_KEY, "Không đồng ý phải có lý do (tối đa 10000 ký tự).");
        CouncilMember member =
                council.getCouncilMembers().stream()
                        .filter(m -> Objects.equals(m.getUser().getId(), actor.getId()))
                        .findFirst()
                        .orElseThrow();
        Review vote =
                Review.builder()
                        .innovation(innovation)
                        .councilMember(member)
                        .scoreLevel(request.approved() ? "SCHOOL_APPROVE" : "SCHOOL_REJECT")
                        .comment(reason)
                        .createdAt(new Date())
                        .updatedAt(new Date())
                        .createdBy(actor.getPersonalId())
                        .updatedBy(actor.getPersonalId())
                        .build();
        votes.saveAndFlush(vote);
        existing.add(vote);
        SchoolVoteSummary after = summarize(council, innovation, actor, existing);
        if (after.eligibleCount() > 0) {
            // Đạt khi ≥ 50% thành viên hợp lệ đồng ý; không thể đạt nữa (kể cả khi mọi phiếu còn
            // lại đồng ý)
            // thì không đạt. Trạng thái công bố (FINAL_APPROVED) chỉ đặt khi tới giai đoạn Công bố.
            if (passes(after.yes(), after.eligibleCount()))
                innovation.setStatus(InnovationStatus.TRUONG_APPROVED);
            else if (!passes(after.yes() + after.pending(), after.eligibleCount()))
                innovation.setStatus(InnovationStatus.TRUONG_REJECTED);
        }
        innovation.setUpdateBy(actor.getPersonalId());
        innovations.save(innovation);
        audit.save(
                new AdminAuditEvent(actor.getPersonalId(), "SCHOOL_INNOVATION_VOTE", innovationId));
        return summarize(council, innovation, actor, existing);
    }

    /**
     * Tổng hợp phiếu của một sáng kiến và xác định người xem có được bỏ phiếu không.
     *
     * <p>Chỉ tính phiếu của thành viên hợp lệ (mỗi người một phiếu). {@code blockedReason} giải
     * thích vì sao không được bỏ phiếu: sai cấp, không là thành viên, đã bỏ phiếu, hội đồng đã
     * đóng, sai trạng thái hồ sơ hoặc ngoài lịch chấm.
     */
    public static SchoolVoteSummary summarize(
            Council council, Innovation idea, User viewer, List<Review> all) {
        Set<String> eligible = CouncilScoringRules.eligibleMembers(council, idea);
        Map<String, Review> valid =
                all.stream()
                        .filter(r -> eligible.contains(r.getCouncilMember().getId()))
                        .collect(
                                Collectors.toMap(
                                        r -> r.getCouncilMember().getId(), r -> r, (a, b) -> a));
        int yes =
                (int)
                        valid.values().stream()
                                .filter(r -> "SCHOOL_APPROVE".equals(r.getScoreLevel()))
                                .count();
        int no = valid.size() - yes;
        CouncilMember own =
                council.getCouncilMembers().stream()
                        .filter(
                                m ->
                                        m.getUser() != null
                                                && Objects.equals(
                                                        m.getUser().getId(), viewer.getId()))
                        .findFirst()
                        .orElse(null);
        Review ownReview = own == null ? null : valid.get(own.getId());
        String reason = null;
        if (council.getReviewCouncilLevelEnum() != ReviewCouncilLevelEnum.TRUONG || !idea.isScore())
            reason = "Hồ sơ không thuộc biểu quyết cấp Trường.";
        else if (eligible.isEmpty())
            reason = "Không có thành viên hợp lệ. Cần điều chỉnh hội đồng.";
        else if (own == null || !eligible.contains(own.getId()))
            reason = "Chỉ thành viên hội đồng được bỏ phiếu.";
        else if (ownReview != null) reason = "Bạn đã gửi phiếu; phiếu không được sửa.";
        else if (council.getStatus() == CouncilStatus.COMPLETED
                || council.getStatus() == CouncilStatus.CANCELLED) reason = "Hội đồng đã kết thúc.";
        else if (!Set.of(InnovationStatus.KHOA_APPROVED, InnovationStatus.PENDING_TRUONG_REVIEW)
                .contains(idea.getStatus()))
            reason = "Kết quả đã chốt hoặc hồ sơ chưa được Khoa thông qua.";
        else {
            try {
                fit.iuh.innovation.service.innovation.support.InnovationSchedule.requireScoring(
                        council.getInnovationRound(),
                        ReviewCouncilLevelEnum.TRUONG,
                        fit.iuh.innovation.service.innovation.support.InnovationSchedule.today());
                CouncilSchedule.requireWorkingDay(
                        council,
                        fit.iuh.innovation.service.innovation.support.InnovationSchedule.today());
            } catch (AppException e) {
                reason = e.getMessage();
            }
        }
        return new SchoolVoteSummary(
                eligible.size(),
                yes,
                no,
                Math.max(0, eligible.size() - valid.size()),
                requiredYes(eligible.size()),
                ownReview == null ? null : "SCHOOL_APPROVE".equals(ownReview.getScoreLevel()),
                reason == null,
                idea.getStatus().name(),
                reason);
    }

    public Map<String, SchoolVoteSummary> summaries(
            Council council, List<Innovation> ideas, User viewer) {
        if (ideas.isEmpty()) return Map.of();
        var grouped =
                votes
                        .findPageVotes(
                                council.getId(), ideas.stream().map(Innovation::getId).toList())
                        .stream()
                        .collect(Collectors.groupingBy(v -> v.getInnovation().getId()));
        return ideas.stream()
                .collect(
                        Collectors.toMap(
                                Innovation::getId,
                                idea ->
                                        summarize(
                                                council,
                                                idea,
                                                viewer,
                                                grouped.getOrDefault(idea.getId(), List.of()))));
    }

    /** Đạt khi số phiếu đồng ý >= 50% số thành viên hợp lệ. */
    public static boolean passes(int yes, int eligible) {
        return eligible > 0 && 2 * yes >= eligible;
    }

    /** Số phiếu đồng ý tối thiểu để đạt (>= 50%). */
    public static int requiredYes(int eligible) {
        return (eligible + 1) / 2;
    }

    /**
     * Hết thời gian biểu quyết (tới giai đoạn Công bố hoặc đợt đã kết thúc): chốt các hồ sơ còn
     * treo theo phiếu đã có (đủ >= 50% đồng ý thì đạt, còn lại không đạt) rồi đóng hội đồng để kết
     * quả chung cuộc hiển thị.
     *
     * @return số hồ sơ được chốt
     */
    public int settle(Council council) {
        if (!legacyVoting(council))
            return 0; // hội đồng chấm điểm: chốt ở CouncilServiceImpl.settleSchoolCouncils
        if (council.getReviewCouncilLevelEnum() != ReviewCouncilLevelEnum.TRUONG
                || council.getStatus() == CouncilStatus.COMPLETED
                || council.getStatus() == CouncilStatus.CANCELLED) return 0;
        int settled = 0;
        for (CouncilInnovation ci : assignments.findByCouncil_Id(council.getId())) {
            Innovation idea = ci.getInnovation();
            if (!idea.isScore()
                    || !Set.of(
                                    InnovationStatus.KHOA_APPROVED,
                                    InnovationStatus.PENDING_TRUONG_REVIEW)
                            .contains(idea.getStatus())) continue;
            Set<String> eligible = CouncilScoringRules.eligibleMembers(council, idea);
            long yes =
                    votes.findVotes(council.getId(), idea.getId()).stream()
                            .filter(
                                    r ->
                                            eligible.contains(r.getCouncilMember().getId())
                                                    && "SCHOOL_APPROVE".equals(r.getScoreLevel()))
                            .map(r -> r.getCouncilMember().getId())
                            .distinct()
                            .count();
            idea.setStatus(
                    passes((int) yes, eligible.size())
                            ? InnovationStatus.TRUONG_APPROVED
                            : InnovationStatus.TRUONG_REJECTED);
            idea.setUpdateBy("SYSTEM");
            innovations.save(idea);
            settled++;
        }
        council.setStatus(CouncilStatus.COMPLETED);
        councils.save(council);
        return settled;
    }

    /** Hội đồng Trường đã có phiếu biểu quyết, tức đang dùng cơ chế cũ. */
    public boolean legacyVoting(Council council) {
        return council != null
                && council.getReviewCouncilLevelEnum() == ReviewCouncilLevelEnum.TRUONG
                && council.getId() != null
                && votes.hasVotes(council.getId());
    }

    public void requireEditableRoster(Council council) {
        if (council.getReviewCouncilLevelEnum() == ReviewCouncilLevelEnum.TRUONG
                && votes.hasVotes(council.getId()))
            throw new AppException(
                    ErrorCode.COUNCIL_COMPLETED_CANNOT_MODIFY,
                    "Danh sách thành viên đã khóa sau phiếu Trường đầu tiên.");
    }

    public void assignEligible(Council council) {
        if (council.getReviewCouncilLevelEnum() != ReviewCouncilLevelEnum.TRUONG
                || council.getStatus() == CouncilStatus.COMPLETED
                || council.getStatus() == CouncilStatus.CANCELLED) return;
        List<Innovation> candidates =
                innovations.findReadyForSchool(council.getInnovationRound().getId());
        for (Innovation idea : candidates) {
            if (assignments.existsByCouncil_IdAndInnovation_Id(council.getId(), idea.getId()))
                continue;
            if (assignments.existsElsewhere(
                    idea.getId(),
                    ReviewCouncilLevelEnum.TRUONG,
                    council.getInnovationRound().getId(),
                    council.getId())) continue;
            assignments.save(
                    CouncilInnovation.builder()
                            .council(council)
                            .innovation(idea)
                            .assignedBy(actorIdOrSystem())
                            .assignedAt(new Date())
                            .build());
            idea.setStatus(InnovationStatus.PENDING_TRUONG_REVIEW);
            council.setStatus(CouncilStatus.IN_PROGRESS);
        }
    }

    /**
     * Sáng kiến thuộc hội đồng Trường này và đã có kết quả hội đồng Khoa.
     *
     * @throws AppException khi hội đồng không phải cấp Trường, sáng kiến không thuộc hội đồng hoặc
     *     chưa qua Khoa
     */
    private Innovation assigned(Council council, String id) {
        if (council.getReviewCouncilLevelEnum() != ReviewCouncilLevelEnum.TRUONG)
            throw new AppException(ErrorCode.INVALID_INNOVATION_STATUS);
        Innovation idea =
                assignments
                        .findByCouncil_IdAndInnovation_Id(council.getId(), id)
                        .orElseThrow(
                                () ->
                                        new AppException(
                                                ErrorCode.INNOVATION_NOT_ASSIGNED_TO_COUNCIL))
                        .getInnovation();
        if (!assignments.hasCompletedFacultyReview(id))
            throw new AppException(ErrorCode.INVALID_INNOVATION_STATUS);
        return idea;
    }

    /** Mã người đang đăng nhập, hoặc {@code "SYSTEM"} khi được gọi từ tác vụ định kỳ. */
    private static String actorIdOrSystem() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        return auth == null || auth.getName() == null || "anonymousUser".equals(auth.getName())
                ? "SYSTEM"
                : auth.getName();
    }

    /** Người dùng đang đăng nhập. */
    private User viewer() {
        return users.findByPersonalId(
                        SecurityContextHolder.getContext().getAuthentication().getName())
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));
    }
}
