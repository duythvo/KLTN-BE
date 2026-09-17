package fit.iuh.service;

import fit.iuh.dto.request.InnovationRoundCreationRequest;
import fit.iuh.dto.response.InnovationRoundCreationResponse;
import fit.iuh.dto.response.InnovationRoundResponse;
import fit.iuh.entity.FormTemplate;

import java.util.List;

public interface InnovationRoundService{
    InnovationRoundCreationResponse createInnovationRound(InnovationRoundCreationRequest request);
    List<InnovationRoundResponse> getAll();
    InnovationRoundCreationResponse getInnovationRoundDetail(String innovationRoundId);


}
