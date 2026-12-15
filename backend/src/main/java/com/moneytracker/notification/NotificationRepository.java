package com.moneytracker.notification;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface NotificationRepository extends JpaRepository<Notification, UUID> {

    /** Locks a batch of pending emails so two app instances never send the same one. */
    @Query(value = """
            SELECT * FROM notifications
            WHERE channel = 'EMAIL' AND status = 'PENDING'
            ORDER BY created_at
            LIMIT :limit
            FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    List<Notification> lockPendingEmails(int limit);

    List<Notification> findByUserIdAndTypeOrderByCreatedAtDesc(UUID userId, String type);
}
