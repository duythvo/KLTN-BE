package fit.iuh.service.impl;

import fit.iuh.dto.request.InnovationRoundCreationRequest;
import fit.iuh.dto.response.InnovationRoundCreationResponse;
import fit.iuh.dto.response.InnovationRoundResponse;
import fit.iuh.entity.*;
import fit.iuh.mapper.*;
import fit.iuh.repository.*;
import fit.iuh.service.InnovationRoundService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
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


        return null;
    }

    @Override
    public List<InnovationRoundResponse> getAll() {
        List<InnovationRound> innovationRounds = innovationRoundRepository.findAll();
        return innovationRounds.stream().map(innovationRoundMapper :: toInnovationRoundResponse).collect(Collectors.toList());
    }

    @Override
    public InnovationRoundCreationResponse getInnovationRoundDetail(String innovationRoundId) {
        InnovationRound innovationRound = innovationRoundRepository.findById(innovationRoundId).orElseThrow();
        return innovationRoundMapper.toInnovationRoundCreationResponse(innovationRound);
    }

}
