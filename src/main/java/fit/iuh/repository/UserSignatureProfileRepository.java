package fit.iuh.repository;

import fit.iuh.entity.UserSignatureProfile;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserSignatureProfileRepository extends JpaRepository<UserSignatureProfile, String> {
}
