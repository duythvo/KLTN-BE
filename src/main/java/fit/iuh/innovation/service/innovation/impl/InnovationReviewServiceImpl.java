package fit.iuh.innovation.service.innovation.impl;

import fit.iuh.innovation.entity.*;
import fit.iuh.innovation.entity.enums.*;
import fit.iuh.innovation.mapper.ScoringCriteriaMapper;
import fit.iuh.innovation.repository.council.*;
import fit.iuh.innovation.repository.innovation.InnovationRepository;
import fit.iuh.innovation.service.council.*;
import fit.iuh.innovation.service.council.impl.SchoolVotingServiceImpl;
import fit.iuh.innovation.service.council.support.CouncilSchedule;
import fit.iuh.innovation.service.council.support.CouncilScoringRules;
import fit.iuh.innovation.service.innovation.InnovationReviewService;
import fit.iuh.innovation.service.innovation.support.InnovationAccess;
import fit.iuh.innovation.service.innovation.support.InnovationSchedule;
import fit.iuh.shared.exception.*;
import java.util.*;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cài đặt {@link InnovationReviewService}. Tác giả không thấy lịch sử xử lý phiếu lệch; người xem
 * chỉ được chấm khi là thành viên hợp lệ, bài có chấm điểm, hội đồng còn mở và đang trong lịch
 * chấm.
 */
@Service
@RequiredArgsConstructor
public class InnovationReviewServiceImpl implements InnovationReviewService {
    private final InnovationRepository ideas;
    private final InnovationAccess access;
    private final CouncilInnovationRepository assignments;
    private final CouncilRepository councils;
    private final ReviewScoreRepository scores;
    private final SchoolVoteRepository votes;
    private final ScoringCriteriaMapper criteriaMapper;
    private final fit.iuh.innovation.repository.AdminAuditRepository audit;

    @Transactional(readOnly = true)
    public List<Progress> progress(List<String> ids) {
        if (ids.size() > 100)
            throw new AppException(ErrorCode.INVALID_KEY, "Tối đa 100 sáng kiến mỗi lần.");
        var ideasById =
                ideas.findAllById(ids).stream()
                        .collect(Collectors.toMap(Innovation::getId, i -> i));
        ideasById.values().forEach(access::requireRead);
        if (ideasById.isEmpty()) return List.of();
        var assigned = assignments.findFacultyForIdeas(ideasById.keySet());
        if (assigned.isEmpty()) return List.of();
        var councilIds = assigned.stream().map(a -> a.getCouncil().getId()).distinct().toList();
        councils.findWithMembersByIds(councilIds);
        var all =
                scores.findForProgress(councilIds).stream()
                        .collect(Collectors.groupingBy(s -> s.getInnovation().getId()));
        return assigned.stream()
                .filter(a -> a.getCouncil().getStatus() != CouncilStatus.CANCELLED)
                .map(
                        a -> {
                            var idea = ideasById.get(a.getInnovation().getId());
                            var c = a.getCouncil();
                            var eligible =
                                    CouncilScoringRules.eligibleScores(
                                            c, idea, all.getOrDefault(idea.getId(), List.of()));
                            return new Progress(
                                    idea.getId(),
                                    c.getName(),
                                    eligible.size(),
                                    CouncilScoringRules.eligibleMembers(c, idea).size(),
                                    eligible.isEmpty()
                                            ? null
                                            : eligible.stream()
                                                    .mapToInt(ReviewScore::getActualScore)
                                                    .average()
                                                    .orElse(0),
                                    c.getStatus() != CouncilStatus.COMPLETED);
                        })
                .toList();
    }

    @Transactional(readOnly = true)
    public List<Group> reviews(String id) {
        var idea =
                ideas.findById(id)
                        .orElseThrow(() -> new AppException(ErrorCode.INNOVATION_NOT_EXISTED));
        access.requireRead(idea);
        var viewer = access.viewer();
        var assigned = assignments.findByInnovation_Id(id);
        if (assigned.isEmpty()) return List.of();
        councils.findWithMembersByIds(assigned.stream().map(a -> a.getCouncil().getId()).toList());
        var all = scores.findByInnovation_Id(id);
        // lịch sử chấm lại / chấp nhận lệch theo phiếu
        // — chỉ người trong hội đồng / quản lý thấy, tác giả không thấy
        java.util.Map<String, List<DeviationEvent>> deviationEvents = new java.util.HashMap<>();
        if (!all.isEmpty() && !CouncilScoringRules.isAuthor(idea, viewer)) {
            var byId =
                    all.stream()
                            .collect(
                                    java.util.stream.Collectors.toMap(
                                            ReviewScore::getId, s -> s, (a, b) -> a));
            var events =
                    audit.findByTargetInAndActionInOrderByCreatedAtAsc(
                            byId.keySet(),
                            List.of("SCORE_RESCORE_REQUESTED", "SCORE_DEVIATION_ACCEPTED"));
            for (var e : events)
                deviationEvents
                        .computeIfAbsent(e.getTarget(), k -> new ArrayList<>())
                        .add(
                                new DeviationEvent(
                                        "SCORE_RESCORE_REQUESTED".equals(e.getAction())
                                                ? "RESCORE_REQUESTED"
                                                : "DEVIATION_ACCEPTED",
                                        Date.from(e.getCreatedAt()),
                                        null));
            deviationEvents.replaceAll(
                    (scoreId, list) -> {
                        var last = list.get(list.size() - 1);
                        list.set(
                                list.size() - 1,
                                new DeviationEvent(
                                        last.action(),
                                        last.at(),
                                        byId.get(scoreId).getDeviationReason()));
                        return list;
                    });
        }
        List<Group> result = new ArrayList<>();
        for (var assignment : assigned) {
            var c = assignment.getCouncil();
            // chỉ hội đồng Trường đã có phiếu bầu cũ mới dùng Đồng ý/Không đồng ý;
            // hội đồng Trường mới chấm điểm như Khoa
            boolean school =
                    c.getReviewCouncilLevelEnum() == ReviewCouncilLevelEnum.TRUONG
                            && votes.hasVotes(c.getId());
            var eligible = CouncilScoringRules.eligibleMembers(c, idea);
            var numeric = CouncilScoringRules.eligibleScores(c, idea, all);
            var ballots = school ? votes.findVotes(c.getId(), id) : List.<Review>of();
            var summary = SchoolVotingServiceImpl.summarize(c, idea, viewer, ballots);
            List<Member> members = new ArrayList<>();
            for (var m : c.getCouncilMembers()) {
                var score =
                        numeric.stream()
                                .filter(s -> s.getCouncilMember().getId().equals(m.getId()))
                                .findFirst()
                                .orElse(null);
                var vote =
                        ballots.stream()
                                .filter(v -> v.getCouncilMember().getId().equals(m.getId()))
                                .findFirst()
                                .orElse(null);
                String comment =
                        vote != null
                                ? vote.getComment()
                                : score != null && score.getContent() != null
                                        ? score.getContent().path("comment").asString("")
                                        : null;
                members.add(
                        new Member(
                                m.getId(),
                                m.getUser().getId(),
                                m.getUser().getFullName(),
                                m.getRole().name(),
                                eligible.contains(m.getId()),
                                school ? vote != null : score != null,
                                school || score == null ? null : score.getActualScore(),
                                vote == null ? null : "SCHOOL_APPROVE".equals(vote.getScoreLevel()),
                                comment,
                                score == null ? null : score.getContent(),
                                vote != null
                                        ? vote.getUpdatedAt()
                                        : score == null ? null : score.getUpdatedAt(),
                                score == null
                                        ? List.of()
                                        : deviationEvents.getOrDefault(score.getId(), List.of())));
            }
            members.sort(Comparator.comparing(Member::name));
            boolean ownEligible =
                    c.getCouncilMembers().stream()
                            .anyMatch(
                                    m ->
                                            m.getUser().getId().equals(viewer.getId())
                                                    && eligible.contains(m.getId()));
            boolean canScore =
                    ownEligible
                            && idea.isScore()
                            && !school
                            && c.getStatus() != CouncilStatus.COMPLETED
                            && c.getStatus() != CouncilStatus.CANCELLED;
            if (canScore)
                try {
                    InnovationSchedule.requireScoring(
                            c.getInnovationRound(),
                            c.getReviewCouncilLevelEnum(),
                            c.getDepartment() == null ? null : c.getDepartment().getId(),
                            InnovationSchedule.today());
                    CouncilSchedule.requireWorkingDay(c, InnovationSchedule.today());
                } catch (AppException e) {
                    canScore = false;
                }
            result.add(
                    new Group(
                            c.getId(),
                            c.getName(),
                            c.getReviewCouncilLevelEnum().name(),
                            c.getStatus().name(),
                            CouncilScoringRules.passingScore(c.getInnovationRound()),
                            school || numeric.isEmpty()
                                    ? null
                                    : numeric.stream()
                                            .mapToInt(ReviewScore::getActualScore)
                                            .average()
                                            .orElse(0),
                            eligible.size(),
                            school ? summary.yes() + summary.no() : numeric.size(),
                            c.getStatus() != CouncilStatus.COMPLETED,
                            summary.yes(),
                            summary.no(),
                            canScore,
                            school && summary.canVote(),
                            ScoringRuleSetServiceImpl.ordered(
                                            c.getInnovationRound().getInnovationDecision())
                                    .stream()
                                    .map(criteriaMapper::toResponse)
                                    .toList(),
                            members,
                            school));
        }
        return result.stream()
                .sorted(Comparator.comparing(Group::level).thenComparing(Group::councilName))
                .toList();
    }
}
