package fit.iuh.innovation.repository.innovation;

import fit.iuh.innovation.entity.RecognitionDecision;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Truy vấn quyết định công nhận sáng kiến. */
public interface RecognitionDecisionRepository extends JpaRepository<RecognitionDecision, String> {
    @Query(
            "select d from RecognitionDecision d join fetch d.innovationRound r where (:roundId is null or r.id = :roundId) order by d.issuedDate desc, d.createdAt desc")
    List<RecognitionDecision> findAllByRound(@Param("roundId") String roundId);

    @Query(
            "select count(d) > 0 from RecognitionDecision d where lower(d.decisionNumber) = lower(:number) and year(d.issuedDate) = :year")
    boolean existsNumberInYear(@Param("number") String number, @Param("year") int year);
}
