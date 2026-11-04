package fit.iuh.evaluation.repository;

import fit.iuh.evaluation.entity.EmulationNomination;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface EmulationNominationRepository extends JpaRepository<EmulationNomination, String> {

    List<EmulationNomination> findByDossierId(String dossierId);

    void deleteByDossierId(String dossierId);
}

