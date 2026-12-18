package com.moneytracker.debt;

import java.util.List;
import java.util.UUID;

import com.moneytracker.common.security.CurrentUser;
import com.moneytracker.debt.DebtService.DebtRequest;
import com.moneytracker.debt.DebtService.DebtView;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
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
@RequestMapping("/api/v1/debts")
@Tag(name = "Lending and borrowing")
@SecurityRequirement(name = "bearer")
class DebtController {

    private final DebtService service;

    DebtController(DebtService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('transaction:read')")
    @Operation(summary = "Money you lent or borrowed, with what is still owed; settled ones only with includeSettled")
    List<DebtView> list(@RequestParam(defaultValue = "false") boolean includeSettled) {
        return service.list(CurrentUser.id(), includeSettled);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('transaction:read')")
    DebtView get(@PathVariable UUID id) {
        return service.get(CurrentUser.id(), id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('transaction:write')")
    @Operation(summary = "Record a debt. Move the money with a LEND or BORROW transaction that carries its debtId")
    DebtView create(@Valid @RequestBody DebtRequest req) {
        return service.create(CurrentUser.id(), req);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('transaction:write')")
    @Operation(summary = "Change a debt; set settledAt to mark it settled")
    DebtView update(@PathVariable UUID id, @Valid @RequestBody DebtRequest req) {
        return service.update(CurrentUser.id(), id, req);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('transaction:write')")
    @Operation(summary = "Delete a debt that has no transactions left")
    void delete(@PathVariable UUID id) {
        service.delete(CurrentUser.id(), id);
    }
}
