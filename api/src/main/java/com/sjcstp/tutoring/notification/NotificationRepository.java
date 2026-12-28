package com.sjcstp.tutoring.notification;

import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface NotificationRepository extends JpaRepository<Notification, Long> {
    List<Notification> findTop100ByUserIdOrderByCreatedAtDescIdDesc(long userId);

    /** 같은 키가 이미 있으면 그대로 둔다. */
    @Modifying
    @Query(nativeQuery = true, value = """
            insert into notifications (user_id, message, link, is_read, dedupe_key, created_at)
            values (:userId, :message, :link, false, :dedupeKey, :now)
            on duplicate key update id = id""")
    void addOnce(long userId, String message, String link, String dedupeKey, Instant now);

    @Modifying
    @Query("update Notification n set n.read = true where n.id = :id and n.userId = :userId")
    void markRead(long id, long userId);
}
