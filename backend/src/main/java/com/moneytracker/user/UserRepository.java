package com.moneytracker.user;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface UserRepository extends JpaRepository<User, UUID> {

    @Query("select u from User u where lower(u.email) = lower(:email) and u.deletedAt is null")
    Optional<User> findActiveByEmail(String email);

    @Query("select u from User u where u.id = :id and u.deletedAt is null")
    Optional<User> findActiveById(UUID id);

    @Query("""
            select u from User u where u.deletedAt is null and (:q is null
                or lower(u.email) like lower(concat('%', cast(:q as string), '%'))
                or lower(u.fullName) like lower(concat('%', cast(:q as string), '%')))
            """)
    Page<User> search(String q, Pageable pageable);
}
