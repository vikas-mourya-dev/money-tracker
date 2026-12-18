package com.moneytracker.recurring;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface RecurringRuleRepository extends JpaRepository<RecurringRule, UUID> {

    @Query("select r from RecurringRule r where r.id = :id and r.userId = :userId")
    Optional<RecurringRule> findOwned(UUID id, UUID userId);

    @Query("select r from RecurringRule r where r.userId = :userId order by r.active desc, r.nextRunAt")
    List<RecurringRule> findAllOwned(UUID userId);

    @Query("select r.id from RecurringRule r where r.active = true and r.nextRunAt <= :now order by r.nextRunAt")
    List<UUID> findDueIds(Instant now, org.springframework.data.domain.Pageable page);

    default List<UUID> findDueIds(Instant now, int limit) {
        return findDueIds(now, org.springframework.data.domain.PageRequest.of(0, limit));
    }

    /** Locks one rule so two app instances never run it twice. */
    @Query(value = "SELECT * FROM recurring_rules WHERE id = :id AND active FOR UPDATE SKIP LOCKED", nativeQuery = true)
    Optional<RecurringRule> lockActive(UUID id);

    @Query("""
            select r from RecurringRule r where r.active = true and r.type = com.moneytracker.transaction.TransactionType.EXPENSE
            and r.nextRunAt > :from and r.nextRunAt <= :to
            """)
    List<RecurringRule> findExpensesDueBetween(Instant from, Instant to);
}
