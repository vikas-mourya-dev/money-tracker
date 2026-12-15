package com.moneytracker.transaction;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;

/** A receipt or bill attached to a transaction. The file itself is in {@code FileStorage}. */
@Entity
@Table(name = "attachments")
public class Attachment {

    @Id
    private UUID id;
    private UUID transactionId;
    private String fileKey;
    private String fileName;
    private String contentType;
    private long sizeBytes;

    @CreationTimestamp
    private Instant createdAt;

    protected Attachment() {
    }

    public Attachment(UUID id, UUID transactionId, String fileKey, String fileName, String contentType, long sizeBytes) {
        this.id = id;
        this.transactionId = transactionId;
        this.fileKey = fileKey;
        this.fileName = fileName;
        this.contentType = contentType;
        this.sizeBytes = sizeBytes;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTransactionId() {
        return transactionId;
    }

    public String getFileKey() {
        return fileKey;
    }

    public String getFileName() {
        return fileName;
    }

    public String getContentType() {
        return contentType;
    }

    public long getSizeBytes() {
        return sizeBytes;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
