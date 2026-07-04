package fit.iuh.repository;

import fit.iuh.entity.DigitalSignature;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DigitalSignatureRepository extends JpaRepository<DigitalSignature, String> {
}
