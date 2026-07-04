package fit.iuh.repository;

import fit.iuh.entity.CouncilMember;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CouncilMemberRepository extends JpaRepository<CouncilMember, String> {
}
