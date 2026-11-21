package fit.iuh.evaluation.repository;

import fit.iuh.evaluation.entity.PartyCell;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface PartyCellRepository extends JpaRepository<PartyCell, String> {
    Optional<PartyCell> findByCode(String code);

    java.util.List<PartyCell> findBySecretaryId(String secretaryId);
}

