package fit.iuh.innovation.repository.council;

import fit.iuh.innovation.entity.CouncilMember;
import fit.iuh.innovation.entity.enums.CouncilRole;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** Truy vấn thành viên hội đồng. */
@Repository
public interface CouncilMemberRepository extends JpaRepository<CouncilMember, String> {
    List<CouncilMember> findByCouncil_Id(String councilId);

    Optional<CouncilMember> findByCouncil_IdAndUser_Id(String councilId, String userId);

    boolean existsByCouncil_IdAndUser_Id(String councilId, String userId);

    /** Dùng cho phân quyền theo membership (principal name = personalId). */
    boolean existsByCouncil_IdAndUser_PersonalId(String councilId, String personalId);

    boolean existsByUser_PersonalId(String personalId);

    /**
     * Chủ tịch của hội đồng (vai trò trong hội đồng, không phải vai trò tài khoản) khi hội đồng
     * chưa kết thúc / huỷ.
     */
    @org.springframework.data.jpa.repository.Query(
            "select count(m) > 0 from CouncilMember m where m.council.id = :councilId and m.user.personalId = :personalId"
                    + " and m.role = fit.iuh.innovation.entity.enums.CouncilRole.CHU_TICH"
                    + " and m.council.status not in (fit.iuh.innovation.entity.enums.CouncilStatus.COMPLETED, fit.iuh.innovation.entity.enums.CouncilStatus.CANCELLED)")
    boolean isActiveChair(
            @Param("councilId") String councilId, @Param("personalId") String personalId);

    long countByCouncil_IdAndRole(String councilId, CouncilRole role);

    /**
     * Người này đã ngồi một hội đồng khác (chưa huỷ) cùng cấp, cùng đợt? Mỗi giảng viên chỉ thuộc
     * một hội đồng mỗi cấp trong đợt.
     */
    @Query(
            "select count(m) > 0 from CouncilMember m where m.user.id = :userId and m.council.innovationRound.id = :roundId"
                    + " and m.council.reviewCouncilLevelEnum = :level and m.council.status <> fit.iuh.innovation.entity.enums.CouncilStatus.CANCELLED"
                    + " and (:excludeCouncilId is null or m.council.id <> :excludeCouncilId)")
    boolean existsInOtherCouncil(
            @Param("userId") String userId,
            @Param("roundId") String roundId,
            @Param("level") fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum level,
            @Param("excludeCouncilId") String excludeCouncilId);

    /** Những người đã ngồi hội đồng (chưa huỷ) của cấp này trong đợt. */
    @Query(
            "select distinct m.user.id from CouncilMember m where m.council.innovationRound.id = :roundId"
                    + " and m.council.reviewCouncilLevelEnum = :level and m.council.status <> fit.iuh.innovation.entity.enums.CouncilStatus.CANCELLED")
    java.util.Set<String> seatedUserIds(
            @Param("roundId") String roundId,
            @Param("level") fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum level);

    /** [userId, tên hội đồng] của những người đã ngồi hội đồng (chưa huỷ) cấp này trong đợt. */
    @Query(
            "select m.user.id, m.council.name from CouncilMember m where m.council.innovationRound.id = :roundId"
                    + " and m.council.reviewCouncilLevelEnum = :level and m.council.status <> fit.iuh.innovation.entity.enums.CouncilStatus.CANCELLED")
    java.util.List<Object[]> seatedCouncilNames(
            @Param("roundId") String roundId,
            @Param("level") fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum level);

    @Query(
            """
           SELECT cm FROM CouncilMember cm
           JOIN FETCH cm.user u
           LEFT JOIN FETCH u.department d
           LEFT JOIN FETCH u.roles r
           WHERE cm.council.id = :councilId
           """)
    List<CouncilMember> findWithUserByCouncilId(@Param("councilId") String councilId);
}
