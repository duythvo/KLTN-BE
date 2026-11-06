package fit.iuh.evaluation.service;

import fit.iuh.evaluation.dto.PersonalCvDto;

public interface PersonalCvService {
    PersonalCvDto getPersonalCv(String userId, String academicYear);
    PersonalCvDto savePersonalCv(PersonalCvDto dto, String actorUserId);
}

