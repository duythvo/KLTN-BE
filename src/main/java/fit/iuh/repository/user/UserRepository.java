package fit.iuh.repository.user;

import fit.iuh.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User,String> {
    boolean existsByPersonalId(String personalId);

    boolean existsByEmail(String email);

    //List<User> findByUsernameContainingIgnoreCaseOrPhoneNumberContaining(String username, String phoneNumber);

    Optional<User> findByPersonalId(String personalId);
}
