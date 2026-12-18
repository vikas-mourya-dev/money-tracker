package com.moneytracker.notification;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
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

    Page<Notification> findByUserIdAndChannelOrderByCreatedAtDesc(UUID userId, String channel, Pageable pageable);

    long countByUserIdAndChannelAndReadAtIsNull(UUID userId, String channel);

    Optional<Notification> findByIdAndUserId(UUID id, UUID userId);

    @Modifying
    @org.springframework.transaction.annotation.Transactional
    @Query("update Notification n set n.readAt = :now where n.userId = :userId and n.channel = 'IN_APP' and n.readAt is null")
    int markAllRead(UUID userId, Instant now);
}
