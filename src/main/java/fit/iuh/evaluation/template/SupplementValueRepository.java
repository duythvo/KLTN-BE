package fit.iuh.evaluation.template;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface SupplementValueRepository extends JpaRepository<SupplementValue, String> {
    Optional<SupplementValue> findByTemplateIdAndOwnerTypeAndOwnerId(String templateId, SupplementValue.OwnerType ownerType, String ownerId);

    List<SupplementValue> findByOwnerTypeAndOwnerIdIn(SupplementValue.OwnerType ownerType, Collection<String> ownerIds);
}
