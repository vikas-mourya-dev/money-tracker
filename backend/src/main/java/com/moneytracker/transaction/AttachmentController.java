package com.moneytracker.transaction;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.moneytracker.common.error.ApiException;
import com.moneytracker.common.error.NotFoundException;
import com.moneytracker.common.security.CurrentUser;
import com.moneytracker.common.storage.FileStorage;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/transactions/{transactionId}/attachments")
@Tag(name = "Transactions")
@SecurityRequirement(name = "bearer")
class AttachmentController {

    private static final Set<String> ALLOWED = Set.of("image/jpeg", "image/png", "image/webp", "image/heic",
            "application/pdf");
    private static final long MAX_BYTES = 10L * 1024 * 1024;
    private static final int MAX_PER_TRANSACTION = 5;

    private final TransactionService transactions;
    private final AttachmentRepository attachments;
    private final FileStorage storage;

    AttachmentController(TransactionService transactions, AttachmentRepository attachments, FileStorage storage) {
        this.transactions = transactions;
        this.attachments = attachments;
        this.storage = storage;
    }

    record AttachmentView(UUID id, String fileName, String contentType, long sizeBytes, Instant createdAt) {
        static AttachmentView of(Attachment a) {
            return new AttachmentView(a.getId(), a.getFileName(), a.getContentType(), a.getSizeBytes(), a.getCreatedAt());
        }
    }

    @GetMapping
    @PreAuthorize("hasAuthority('transaction:read')")
    @Transactional(readOnly = true)
    public List<AttachmentView> list(@PathVariable UUID transactionId) {
        transactions.owned(CurrentUser.id(), transactionId);
        return attachments.findByTransactionIdOrderByCreatedAt(transactionId).stream().map(AttachmentView::of).toList();
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('transaction:write')")
    @Transactional
    @Operation(summary = "Attach a receipt photo or PDF (up to 10 MB, 5 per transaction)")
    public AttachmentView upload(@PathVariable UUID transactionId, @RequestPart("file") MultipartFile file) throws IOException {
        UUID userId = CurrentUser.id();
        transactions.owned(userId, transactionId);
        if (file.isEmpty() || file.getSize() > MAX_BYTES) {
            throw ApiException.badRequest("invalid-file", "Attach a file of up to 10 MB.");
        }
        String type = file.getContentType() == null ? "" : file.getContentType().toLowerCase();
        if (!ALLOWED.contains(type)) {
            throw ApiException.badRequest("invalid-file-type", "Attach a JPEG, PNG, WebP, HEIC or PDF file.");
        }
        if (attachments.countByTransactionId(transactionId) >= MAX_PER_TRANSACTION) {
            throw ApiException.badRequest("too-many-files", "A transaction can have at most 5 attachments.");
        }
        UUID id = UUID.randomUUID();
        String key = userId + "/" + transactionId + "/" + id;
        storage.save(key, file.getInputStream());
        String name = file.getOriginalFilename() == null || file.getOriginalFilename().isBlank()
                ? "attachment" : file.getOriginalFilename().replaceAll("[\\\\/\\r\\n\"]", "_");
        return AttachmentView.of(attachments.save(new Attachment(id, transactionId, key,
                name.length() > 255 ? name.substring(0, 255) : name, type, file.getSize())));
    }

    @GetMapping("/{attachmentId}")
    @PreAuthorize("hasAuthority('transaction:read')")
    @Transactional(readOnly = true)
    public ResponseEntity<InputStreamResource> download(@PathVariable UUID transactionId, @PathVariable UUID attachmentId)
            throws IOException {
        transactions.owned(CurrentUser.id(), transactionId);
        Attachment a = attachments.findByIdAndTransactionId(attachmentId, transactionId)
                .orElseThrow(() -> new NotFoundException("Attachment", attachmentId));
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(a.getContentType()))
                .contentLength(a.getSizeBytes())
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline().filename(a.getFileName()).build().toString())
                .body(new InputStreamResource(storage.open(a.getFileKey())));
    }

    @DeleteMapping("/{attachmentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('transaction:write')")
    @Transactional
    public void delete(@PathVariable UUID transactionId, @PathVariable UUID attachmentId) throws IOException {
        transactions.owned(CurrentUser.id(), transactionId);
        Attachment a = attachments.findByIdAndTransactionId(attachmentId, transactionId)
                .orElseThrow(() -> new NotFoundException("Attachment", attachmentId));
        attachments.delete(a);
        storage.delete(a.getFileKey());
    }
}
