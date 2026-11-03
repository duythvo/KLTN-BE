package fit.iuh.innovation.repository;

import fit.iuh.innovation.entity.UserSignatureProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface UserSignatureProfileRepository extends JpaRepository<UserSignatureProfile, String> {
}
