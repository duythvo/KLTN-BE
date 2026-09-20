package fit.iuh.service.innovation.impl;

import fit.iuh.dto.request.innovation.InnovationRoundCreationRequest;
import fit.iuh.dto.response.PageResponse;
import fit.iuh.dto.response.InnovationRoundCreationResponse;
import fit.iuh.dto.response.InnovationRoundResponse;
import fit.iuh.entity.*;
import fit.iuh.mapper.*;
import fit.iuh.repository.innovation.InnovationDecisionRepository;
import fit.iuh.repository.innovation.InnovationRoundRepository;
import fit.iuh.service.innovation.InnovationRoundService;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.domain.Pageable;

import java.util.HashSet;
import java.util.List;

@Service
@RequiredArgsConstructor
public class InnovationRoundServiceImpl implements InnovationRoundService {
    private final InnovationRoundRepository innovationRoundRepository;
    private final InnovationRoundMapper innovationRoundMapper;
    private final InnovationDecisionMapper innovationDecisionMapper;
    private final InnovationPhaseMapper innovationPhaseMapper;
    private final InnovationDecisionRepository innovationDecisionRepository;

    @Override
    @Transactional
    @CacheEvict(value = "innovation-rounds", allEntries = true)
    public InnovationRoundCreationResponse createInnovationRound(InnovationRoundCreationRequest request) {
        InnovationRound innovationRound = innovationRoundMapper.toInnovationRound(request);

        InnovationDecision innovationDecision = innovationDecisionMapper.toInnovationDecision(request.innovationDecisionRequest());

        List<InnovationPhase> innovationPhases = innovationPhaseMapper.toInnovationPhase(request.innovationPhaseRequests());

        //Set Relationship
        innovationRound.setInnovationDecision(innovationDecision);
        innovationDecision.getInnovationRounds().add(innovationRound);
        
        innovationRound.setInnovationPhases(new HashSet<>(innovationPhases));
        innovationPhases.forEach(phase->
                phase.setInnovationRound(innovationRound));

        innovationDecision.getScoringCriteria().forEach(criteria->{
            criteria.setInnovationDecision(innovationDecision);
            System.out.println(criteria.getSubCriteria());
            if (criteria.getSubCriteria() == null) {
                criteria.setSubCriteria(new HashSet<>());
            } else {
                criteria.getSubCriteria().forEach(sub -> sub.setScoringCriteria(criteria));
            }
        });


        innovationDecisionRepository.save(innovationDecision);

        innovationRoundRepository.save(innovationRound);

        return null;
    }

    @Override
    @Transactional(readOnly = true)
    @Cacheable(value = "innovation-rounds", key = "'list:' + #keyword + ':' + #status + ':' + #year + ':' + #active + ':' + #pageable.pageNumber + ':' + #pageable.pageSize")
    public PageResponse<InnovationRoundResponse> getAll(String keyword, String status, String year, Boolean active, Pageable pageable) {
        var page = innovationRoundRepository.searchInnovationRounds(keyword, status, year, active, pageable)
                .map(innovationRoundMapper::toInnovationRoundResponse);
        return PageResponse.from(page);
    }

    @Override
    @Transactional(readOnly = true)
    @Cacheable(value = "innovation-round", key = "#innovationRoundId")
    public InnovationRoundCreationResponse getInnovationRoundDetail(String innovationRoundId) {
        InnovationRound innovationRound = innovationRoundRepository.findById(innovationRoundId).orElseThrow();
        return innovationRoundMapper.toInnovationRoundCreationResponse(innovationRound);
    }

}
