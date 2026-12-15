package com.moneytracker.transaction;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

public interface TransactionRepository extends JpaRepository<Transaction, UUID>, JpaSpecificationExecutor<Transaction> {

    @Query("select t from Transaction t where t.id = :id and t.userId = :userId and t.deletedAt is null")
    Optional<Transaction> findOwned(UUID id, UUID userId);
}
