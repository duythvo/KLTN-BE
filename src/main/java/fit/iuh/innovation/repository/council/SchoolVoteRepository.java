package fit.iuh.innovation.repository.council;

import fit.iuh.innovation.entity.Review;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Truy vấn phiếu biểu quyết cấp Trường (cơ chế cũ). */
public interface SchoolVoteRepository extends JpaRepository<Review, String> {
    @Query(
            "SELECT r FROM Review r JOIN FETCH r.councilMember m JOIN FETCH m.user WHERE m.council.id=:councilId AND r.innovation.id IN :ids AND r.scoreLevel IN ('SCHOOL_APPROVE','SCHOOL_REJECT')")
    List<Review> findPageVotes(
            @Param("councilId") String councilId, @Param("ids") List<String> ids);

    @Query(
            """
        SELECT r FROM Review r JOIN FETCH r.councilMember m JOIN FETCH m.user
        WHERE m.council.id = :councilId AND r.innovation.id = :innovationId
          AND r.scoreLevel IN ('SCHOOL_APPROVE','SCHOOL_REJECT')
        """)
    List<Review> findVotes(
            @Param("councilId") String councilId, @Param("innovationId") String innovationId);

    @Query(
            "SELECT COUNT(r)>0 FROM Review r WHERE r.councilMember.council.id=:id AND r.scoreLevel IN ('SCHOOL_APPROVE','SCHOOL_REJECT')")
    boolean hasVotes(@Param("id") String id);
}
