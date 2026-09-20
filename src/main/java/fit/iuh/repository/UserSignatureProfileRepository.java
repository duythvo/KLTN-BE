package fit.iuh.repository;

import fit.iuh.entity.UserSignatureProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface UserSignatureProfileRepository extends JpaRepository<UserSignatureProfile, String> {
}
