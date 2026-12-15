package com.moneytracker.account;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface AccountRepository extends JpaRepository<Account, UUID> {

    @Query("select a from Account a where a.id = :id and a.userId = :userId and a.deletedAt is null")
    Optional<Account> findOwned(UUID id, UUID userId);

    @Query("""
            select a from Account a where a.userId = :userId and a.deletedAt is null
            and (:includeArchived = true or a.archived = false) order by a.archived, a.name
            """)
    List<Account> findAllOwned(UUID userId, boolean includeArchived);

    @Query("""
            select a from Account a where a.userId = :userId and a.deletedAt is null
            and lower(a.name) = lower(:name)
            """)
    Optional<Account> findOwnedByName(UUID userId, String name);
}
