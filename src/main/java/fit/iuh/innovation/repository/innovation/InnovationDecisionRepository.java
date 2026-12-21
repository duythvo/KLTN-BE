package fit.iuh.innovation.repository.innovation;

import fit.iuh.innovation.entity.InnovationDecision;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/** Truy vấn quyết định / bộ quy tắc chấm (kể cả khóa thư viện khi ghi). */
@Repository
public interface InnovationDecisionRepository extends JpaRepository<InnovationDecision, String> {
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query(
            value =
                    "INSERT INTO innovation_decision(innovation_decision_id,library_template,default_rule,archived,passing_score,created_at) VALUES (:id,true,false,false,80,CURRENT_TIMESTAMP) ON CONFLICT(innovation_decision_id) DO NOTHING",
            nativeQuery = true)
    void insertDefaultShell(@org.springframework.data.repository.query.Param("id") String id);

    java.util.List<InnovationDecision> findByLibraryTemplateTrueOrderByCreatedAtDesc();

    java.util.Optional<InnovationDecision>
            findFirstByLibraryTemplateTrueAndDefaultRuleTrueAndArchivedFalse();

    boolean existsBySourceDecisionId(String id);

    boolean existsByDecisionFilePathAndIdNot(String path, String id);

    @org.springframework.data.jpa.repository.Lock(
            jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query(
            "SELECT d FROM InnovationDecision d WHERE d.libraryTemplate=true ORDER BY d.id")
    java.util.List<InnovationDecision> lockLibrary();
}
