package fit.iuh.repository.council;

import fit.iuh.entity.CouncilMember;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CouncilMemberRepository extends JpaRepository<CouncilMember, String> {
	List<CouncilMember> findByCouncil_Id(String councilId);

	Optional<CouncilMember> findByCouncil_IdAndUser_Id(String councilId, String userId);

	boolean existsByCouncil_IdAndUser_Id(String councilId, String userId);
}
