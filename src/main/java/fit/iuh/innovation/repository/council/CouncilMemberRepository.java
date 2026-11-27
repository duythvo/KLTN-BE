package fit.iuh.innovation.repository.council;
import fit.iuh.shared.entity.Role;
import fit.iuh.shared.entity.Department;
import fit.iuh.shared.entity.User;

import fit.iuh.innovation.entity.CouncilMember;
import fit.iuh.innovation.entity.enums.CouncilRole;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CouncilMemberRepository extends JpaRepository<CouncilMember, String> {
    List<CouncilMember> findByCouncil_Id(String councilId);

    Optional<CouncilMember> findByCouncil_IdAndUser_Id(String councilId, String userId);

    boolean existsByCouncil_IdAndUser_Id(String councilId, String userId);

    /** Dùng cho phân quyền theo membership (principal name = personalId). */
    boolean existsByCouncil_IdAndUser_PersonalId(String councilId, String personalId);

    boolean existsByUser_PersonalId(String personalId);

    /** Chủ tịch của hội đồng (vai trò trong hội đồng, không phải vai trò tài khoản) khi hội đồng chưa kết thúc / huỷ. */
    @org.springframework.data.jpa.repository.Query("select count(m) > 0 from CouncilMember m where m.council.id = :councilId and m.user.personalId = :personalId"
            + " and m.role = fit.iuh.innovation.entity.enums.CouncilRole.CHU_TICH"
            + " and m.council.status not in (fit.iuh.innovation.entity.enums.CouncilStatus.COMPLETED, fit.iuh.innovation.entity.enums.CouncilStatus.CANCELLED)")
    boolean isActiveChair(@Param("councilId") String councilId, @Param("personalId") String personalId);

    long countByCouncil_IdAndRole(String councilId, CouncilRole role);

    @Query("""
           SELECT cm FROM CouncilMember cm
           JOIN FETCH cm.user u
           LEFT JOIN FETCH u.department d
           LEFT JOIN FETCH u.roles r
           WHERE cm.council.id = :councilId
           """)
    List<CouncilMember> findWithUserByCouncilId(@Param("councilId") String councilId);
}
