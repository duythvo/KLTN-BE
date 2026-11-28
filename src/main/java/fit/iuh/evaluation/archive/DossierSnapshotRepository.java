package fit.iuh.evaluation.archive;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface DossierSnapshotRepository extends JpaRepository<DossierSnapshot, String> {
    Optional<DossierSnapshot> findByDossierIdAndArchiveKey(String dossierId, String archiveKey);

    @Query("select s.archiveKey from DossierSnapshot s where s.dossierId = :dossierId")
    List<String> findKeysByDossierId(String dossierId);
}
