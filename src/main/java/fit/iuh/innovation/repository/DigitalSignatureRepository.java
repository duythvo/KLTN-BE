package fit.iuh.innovation.repository;

import fit.iuh.innovation.entity.DigitalSignature;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface DigitalSignatureRepository extends JpaRepository<DigitalSignature, String> {
}
