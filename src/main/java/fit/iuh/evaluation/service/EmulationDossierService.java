package fit.iuh.evaluation.service;

import fit.iuh.evaluation.dto.EmulationDossierRequestDto;
import fit.iuh.evaluation.dto.EmulationDossierResponseDto;

import java.util.List;

public interface EmulationDossierService {

    EmulationDossierResponseDto getDossier(String periodId, String departmentId, String actorPersonalId);

    EmulationDossierResponseDto saveDraft(EmulationDossierRequestDto request, String actorPersonalId);

    EmulationDossierResponseDto submitDossier(EmulationDossierRequestDto request, String actorPersonalId);

    EmulationDossierResponseDto approveDossier(String id, String councilNote, String actorPersonalId);

    EmulationDossierResponseDto returnDossier(String id, String reason, String actorPersonalId);

    List<EmulationDossierResponseDto> getDossiersByPeriod(String periodId);
}

