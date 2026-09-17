package fit.iuh.service.innovation.impl;

import fit.iuh.dto.request.innovation.InnovationRoundCreationRequest;
import fit.iuh.dto.response.PageResponse;
import fit.iuh.dto.response.InnovationRoundCreationResponse;
import fit.iuh.dto.response.InnovationRoundResponse;
import fit.iuh.entity.*;
import fit.iuh.mapper.*;
import fit.iuh.repository.innovation.InnovationDecisionRepository;
import fit.iuh.repository.innovation.InnovationRoundRepository;
import fit.iuh.service.cache.RedisJsonCacheService;
import fit.iuh.service.innovation.InnovationRoundService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.domain.Pageable;

import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class InnovationRoundServiceImpl implements InnovationRoundService {
    private final InnovationRoundRepository innovationRoundRepository;
    private final InnovationRoundMapper innovationRoundMapper;
    private final InnovationDecisionMapper innovationDecisionMapper;
    private final InnovationPhaseMapper innovationPhaseMapper;
    private final InnovationDecisionRepository innovationDecisionRepository;
    private final RedisJsonCacheService cacheService;

    @Override
    @Transactional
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
        cacheService.evictByPrefix("innovation-rounds:list:");
        cacheService.evictByPrefix("innovation-round:detail:");
        cacheService.evictByPrefix("innovation-round:active:");


        return null;
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<InnovationRoundResponse> getAll(String keyword, String status, String year, Boolean active, Pageable pageable) {
        String cacheKey = "innovation-rounds:list:" + String.valueOf(keyword) + ":" + String.valueOf(status) + ":" + String.valueOf(year) + ":" + String.valueOf(active) + ":" + pageable.getPageNumber() + ":" + pageable.getPageSize();
        return cacheService.getPage(cacheKey, InnovationRoundResponse.class)
                .orElseGet(() -> {
                    var page = innovationRoundRepository.searchInnovationRounds(keyword, status, year, active, pageable)
                            .map(innovationRoundMapper::toInnovationRoundResponse);
                    PageResponse<InnovationRoundResponse> response = PageResponse.from(page);
                    cacheService.putPage(cacheKey, response, Duration.ofMinutes(10), InnovationRoundResponse.class);
                    return response;
                });
    }

    @Override
    @Transactional(readOnly = true)
    public InnovationRoundCreationResponse getInnovationRoundDetail(String innovationRoundId) {
        String cacheKey = "innovation-round:detail:" + innovationRoundId;
        return cacheService.get(cacheKey, InnovationRoundCreationResponse.class)
                .orElseGet(() -> {
                    InnovationRound innovationRound = innovationRoundRepository.findById(innovationRoundId).orElseThrow();
                    InnovationRoundCreationResponse response = innovationRoundMapper.toInnovationRoundCreationResponse(innovationRound);
                    cacheService.put(cacheKey, response, Duration.ofMinutes(10));
                    return response;
                });
    }

}
