package com.moneytracker.transaction;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.moneytracker.common.security.CurrentUser;
import com.moneytracker.common.web.PageResponse;
import com.moneytracker.transaction.TransactionDtos.BulkTransactionRequest;
import com.moneytracker.transaction.TransactionDtos.TransactionRequest;
import com.moneytracker.transaction.TransactionDtos.TransactionView;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/transactions")
@Tag(name = "Transactions")
@SecurityRequirement(name = "bearer")
@Validated
class TransactionController {

    private final TransactionService service;

    TransactionController(TransactionService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('transaction:read')")
    @Operation(summary = "List transactions, newest first, with optional filters")
    PageResponse<TransactionView> list(
            @RequestParam(required = false) TransactionType type,
            @RequestParam(required = false) UUID accountId,
            @RequestParam(required = false) UUID categoryId,
            @RequestParam(required = false) String tag,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(required = false) BigDecimal minAmount,
            @RequestParam(required = false) BigDecimal maxAmount,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "50") @Min(1) @Max(200) int size) {
        TransactionFilter filter = new TransactionFilter(type, accountId,
                categoryId == null ? null : List.of(categoryId), tag, from, to, minAmount, maxAmount, q);
        return service.list(CurrentUser.id(), filter, PageRequest.of(page, size,
                Sort.by(Sort.Order.desc("occurredAt"), Sort.Order.desc("createdAt"))));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('transaction:read')")
    TransactionView get(@PathVariable UUID id) {
        return service.get(CurrentUser.id(), id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('transaction:write')")
    @Operation(summary = "Add income, an expense or a transfer; missing accounts and category use your defaults")
    TransactionView create(@Valid @RequestBody TransactionRequest req) {
        return service.create(CurrentUser.id(), req);
    }

    @PostMapping("/bulk")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('transaction:write')")
    @Operation(summary = "Add up to 500 transactions at once; all are saved or none")
    List<TransactionView> bulk(@Valid @RequestBody BulkTransactionRequest req) {
        return service.createAll(CurrentUser.id(), req.transactions());
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('transaction:write')")
    @Operation(summary = "Replace a transaction; balances are corrected")
    TransactionView update(@PathVariable UUID id, @Valid @RequestBody TransactionRequest req) {
        return service.update(CurrentUser.id(), id, req);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('transaction:write')")
    @Operation(summary = "Delete a transaction; balances are corrected")
    void delete(@PathVariable UUID id) {
        service.delete(CurrentUser.id(), id);
    }

    @GetMapping("/tags")
    @PreAuthorize("hasAuthority('transaction:read')")
    @Operation(summary = "Tags you have used")
    List<String> tags() {
        return service.tagNames(CurrentUser.id());
    }
}
