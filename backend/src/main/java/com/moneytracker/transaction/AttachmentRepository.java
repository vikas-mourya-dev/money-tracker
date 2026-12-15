package com.moneytracker.transaction;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AttachmentRepository extends JpaRepository<Attachment, UUID> {

    List<Attachment> findByTransactionIdOrderByCreatedAt(UUID transactionId);

    Optional<Attachment> findByIdAndTransactionId(UUID id, UUID transactionId);

    long countByTransactionId(UUID transactionId);
}
