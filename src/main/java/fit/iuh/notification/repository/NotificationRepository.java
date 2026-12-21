package fit.iuh.notification.repository;

import fit.iuh.notification.entity.Notification;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Truy vấn thông báo của người dùng. */
public interface NotificationRepository extends JpaRepository<Notification, String> {

    Page<Notification> findByUserIdOrderByCreatedAtDesc(String userId, Pageable pageable);

    long countByUserIdAndReadFalse(String userId);

    boolean existsByDedupKey(String dedupKey);

    List<Notification> findByDedupKeyIn(Collection<String> dedupKeys);

    @Modifying
    @Query(
            "update Notification n set n.read = true, n.readAt = :now where n.userId = :userId and n.read = false")
    int markAllRead(@Param("userId") String userId, @Param("now") Instant now);

    @Modifying
    @Query("delete from Notification n where n.type in :types and n.createdAt <= :until")
    int deleteByTypeInAndCreatedAtBefore(
            @Param("types") Collection<Notification.Type> types, @Param("until") Instant until);

    @Modifying
    @Query("delete from Notification n where n.type in :types and n.referenceLink in :links")
    int deleteByTypeInAndReferenceLinkIn(
            @Param("types") Collection<Notification.Type> types,
            @Param("links") Collection<String> links);
}
