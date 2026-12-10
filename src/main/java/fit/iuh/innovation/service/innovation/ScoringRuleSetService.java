package fit.iuh.innovation.service.innovation;

import fit.iuh.innovation.dto.request.innovation.*;
import fit.iuh.innovation.dto.response.ScoringCriteriaResponse;
import fit.iuh.innovation.entity.*;
import fit.iuh.innovation.mapper.ScoringCriteriaMapper;
import fit.iuh.innovation.repository.innovation.InnovationDecisionRepository;
import fit.iuh.innovation.service.council.CouncilScoringRules;
import fit.iuh.shared.exception.*;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;
import java.util.*;

public interface ScoringRuleSetService {
    public record RuleSet(String id,String decisionNumber,String title,Date issuedDate,String contentGuide,int passingScore,
                          boolean defaultRule,boolean archived,boolean used,List<ScoringCriteriaResponse> scoringCriteria,String decisionFileName,
                          int deviationThreshold,int criterionDeviationPct) {}

    List<RuleSet> list(boolean includeArchived);
    /** Thư viện quyết định có lọc (status: ALL / ACTIVE / DEFAULT / ARCHIVED; từ khoá không dấu trên tên + số QĐ) và phân trang. */
    fit.iuh.shared.dto.response.PageResponse<RuleSet> search(String keyword,String status,int page,int size);
    RuleSet get(String id);
    RuleSet defaults();
    RuleSet create(InnovationDecisionRequest request);
    RuleSet update(String id,InnovationDecisionRequest request);
    RuleSet makeDefault(String id);
    RuleSet archive(String id);
    InnovationDecision forRound(InnovationDecisionRequest request);
    void configure(InnovationDecision target,InnovationDecisionRequest request);
}
