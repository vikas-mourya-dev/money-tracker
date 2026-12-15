package com.moneytracker.transaction;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface TagRepository extends JpaRepository<Tag, UUID> {

    @Query("select t from Tag t where t.userId = :userId and lower(t.name) = lower(:name)")
    Optional<Tag> findOwnedByName(UUID userId, String name);

    @Query("select t from Tag t where t.userId = :userId order by t.name")
    List<Tag> findAllOwned(UUID userId);
}
