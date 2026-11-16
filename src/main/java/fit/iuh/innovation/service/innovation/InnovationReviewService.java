package fit.iuh.innovation.service.innovation;
import fit.iuh.innovation.dto.response.ScoringCriteriaResponse;
import fit.iuh.innovation.entity.*;
import fit.iuh.innovation.entity.enums.*;
import fit.iuh.innovation.mapper.ScoringCriteriaMapper;
import fit.iuh.innovation.repository.innovation.InnovationRepository;
import fit.iuh.innovation.repository.council.*;
import fit.iuh.innovation.service.council.*;
import fit.iuh.shared.exception.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import java.util.*;
import java.util.stream.Collectors;
@Service @RequiredArgsConstructor
public class InnovationReviewService {
    private final InnovationRepository ideas;
    private final InnovationAccess access;
    private final CouncilInnovationRepository assignments;
    private final CouncilRepository councils;
    private final ReviewScoreRepository scores;
    private final SchoolVoteRepository votes;
    private final ScoringCriteriaMapper criteriaMapper;
    public record Member(String memberId,String userId,String name,String role,boolean eligible,boolean submitted,Integer score,Boolean approved,String comment,JsonNode content,Date updatedAt){}
    public record Group(String councilId,String councilName,String level,String status,int passingScore,Double averageScore,int eligibleCount,int submittedCount,boolean provisional,int yes,int no,boolean canScore,boolean canVote,List<ScoringCriteriaResponse> criteria,List<Member> members){}
    public record Progress(String innovationId,String councilName,int submittedCount,int eligibleCount,Double averageScore,boolean provisional){}
    @Transactional(readOnly=true)
    public List<Progress> progress(List<String> ids){
        if(ids.size()>100)throw new AppException(ErrorCode.INVALID_KEY,"Tối đa 100 sáng kiến mỗi lần.");
        var ideasById=ideas.findAllById(ids).stream().collect(Collectors.toMap(Innovation::getId,i->i));
        ideasById.values().forEach(access::requireRead);
        if(ideasById.isEmpty())return List.of();
        var assigned=assignments.findFacultyForIdeas(ideasById.keySet());
        if(assigned.isEmpty())return List.of();
        var councilIds=assigned.stream().map(a->a.getCouncil().getId()).distinct().toList();
        councils.findWithMembersByIds(councilIds);
        var all=scores.findForProgress(councilIds).stream().collect(Collectors.groupingBy(s->s.getInnovation().getId()));
        return assigned.stream().filter(a->a.getCouncil().getStatus()!=CouncilStatus.CANCELLED).map(a->{
            var idea=ideasById.get(a.getInnovation().getId());var c=a.getCouncil();
            var eligible=CouncilScoringRules.eligibleScores(c,idea,all.getOrDefault(idea.getId(),List.of()));
            return new Progress(idea.getId(),c.getName(),eligible.size(),CouncilScoringRules.eligibleMembers(c,idea).size(),
                eligible.isEmpty()?null:eligible.stream().mapToInt(ReviewScore::getActualScore).average().orElse(0),c.getStatus()!=CouncilStatus.COMPLETED);
        }).toList();
    }
    @Transactional(readOnly=true)
    public List<Group> reviews(String id){
        var idea=ideas.findById(id).orElseThrow(()->new AppException(ErrorCode.INNOVATION_NOT_EXISTED));access.requireRead(idea);
        var viewer=access.viewer();var assigned=assignments.findByInnovation_Id(id);
        if(assigned.isEmpty())return List.of();
        councils.findWithMembersByIds(assigned.stream().map(a->a.getCouncil().getId()).toList());
        var all=scores.findByInnovation_Id(id);
        List<Group> result=new ArrayList<>();
        for(var assignment:assigned){
            var c=assignment.getCouncil();boolean school=c.getReviewCouncilLevelEnum()==ReviewCouncilLevelEnum.TRUONG;
            var eligible=CouncilScoringRules.eligibleMembers(c,idea);
            var numeric=CouncilScoringRules.eligibleScores(c,idea,all);
            var ballots=school?votes.findVotes(c.getId(),id):List.<Review>of();
            var summary=SchoolVotingService.summarize(c,idea,viewer,ballots);
            List<Member> members=new ArrayList<>();
            for(var m:c.getCouncilMembers()){
                var score=numeric.stream().filter(s->s.getCouncilMember().getId().equals(m.getId())).findFirst().orElse(null);
                var vote=ballots.stream().filter(v->v.getCouncilMember().getId().equals(m.getId())).findFirst().orElse(null);
                String comment=vote!=null?vote.getComment():score!=null&&score.getContent()!=null?score.getContent().path("comment").asString(""):null;
                members.add(new Member(m.getId(),m.getUser().getId(),m.getUser().getFullName(),m.getRole().name(),eligible.contains(m.getId()),school?vote!=null:score!=null,
                    school||score==null?null:score.getActualScore(),vote==null?null:"SCHOOL_APPROVE".equals(vote.getScoreLevel()),comment,score==null?null:score.getContent(),vote!=null?vote.getUpdatedAt():score==null?null:score.getUpdatedAt()));
            }
            members.sort(Comparator.comparing(Member::name));
            boolean ownEligible=c.getCouncilMembers().stream().anyMatch(m->m.getUser().getId().equals(viewer.getId())&&eligible.contains(m.getId()));
            boolean canScore=ownEligible&&idea.isScore()&&!school&&c.getStatus()!=CouncilStatus.COMPLETED&&c.getStatus()!=CouncilStatus.CANCELLED;
            if(canScore)try{InnovationSchedule.requireScoring(c.getInnovationRound(),ReviewCouncilLevelEnum.KHOA,InnovationSchedule.today());CouncilSchedule.requireWorkingDay(c,InnovationSchedule.today());}catch(AppException e){canScore=false;}
            result.add(new Group(c.getId(),c.getName(),c.getReviewCouncilLevelEnum().name(),c.getStatus().name(),CouncilScoringRules.passingScore(c.getInnovationRound()),
                school||numeric.isEmpty()?null:numeric.stream().mapToInt(ReviewScore::getActualScore).average().orElse(0),eligible.size(),school?summary.yes()+summary.no():numeric.size(),
                c.getStatus()!=CouncilStatus.COMPLETED,summary.yes(),summary.no(),canScore,school&&summary.canVote(),
                ScoringRuleSetService.ordered(c.getInnovationRound().getInnovationDecision()).stream().map(criteriaMapper::toResponse).toList(),members));
        }
        return result.stream().sorted(Comparator.comparing(Group::level).thenComparing(Group::councilName)).toList();
    }
}
