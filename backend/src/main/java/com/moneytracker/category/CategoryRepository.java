package com.moneytracker.category;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface CategoryRepository extends JpaRepository<Category, UUID> {

    @Query("""
            select c from Category c where (c.userId is null or c.userId = :userId)
            and (:type is null or c.type = :type)
            and (:includeArchived = true or c.archived = false)
            order by c.type, c.name
            """)
    List<Category> findVisible(UUID userId, CategoryType type, boolean includeArchived);

    @Query("""
            select c from Category c where (c.userId is null or c.userId = :userId)
            and c.type = :type and lower(c.name) = lower(:name)
            """)
    List<Category> findVisibleByName(UUID userId, CategoryType type, String name);

    @Query("select c.id from Category c where c.parentId = :parentId")
    List<UUID> findChildIds(UUID parentId);

    default Optional<Category> findVisible(UUID userId, UUID id) {
        return findById(id).filter(c -> c.isVisibleTo(userId));
    }
}
