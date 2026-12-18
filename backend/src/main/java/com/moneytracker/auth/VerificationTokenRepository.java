package com.moneytracker.auth;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface VerificationTokenRepository extends JpaRepository<VerificationToken, UUID> {

    Optional<VerificationToken> findByTokenHashAndType(String tokenHash, String type);

    /** Locked, so two guesses at the same time can't both slip past the try counter. */
    @org.springframework.data.jpa.repository.Lock(javax.persistence.LockModeType.PESSIMISTIC_WRITE)
    Optional<VerificationToken> findFirstByUserIdAndTypeAndUsedAtIsNullOrderByCreatedAtDesc(UUID userId, String type);

    long countByUserIdAndTypeAndCreatedAtAfter(UUID userId, String type, Instant after);

    boolean existsByUserIdAndTypeAndCreatedAtAfter(UUID userId, String type, Instant after);

    @Modifying
    @org.springframework.transaction.annotation.Transactional
    @Query("update VerificationToken t set t.usedAt = :now where t.userId = :userId and t.type = :type and t.usedAt is null")
    int invalidateAll(UUID userId, String type, Instant now);
}
