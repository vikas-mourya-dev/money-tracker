package com.moneytracker.budget;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface BudgetRepository extends JpaRepository<Budget, UUID> {

    @Query("select b from Budget b where b.id = :id and b.userId = :userId")
    Optional<Budget> findOwned(UUID id, UUID userId);

    @Query("select b from Budget b where b.userId = :userId order by b.active desc, b.createdAt")
    List<Budget> findAllOwned(UUID userId);

    @Query("select b from Budget b where b.userId = :userId and b.active = true")
    List<Budget> findActive(UUID userId);
}
