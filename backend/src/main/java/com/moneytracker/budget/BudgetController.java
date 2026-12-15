package com.moneytracker.budget;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import com.moneytracker.budget.BudgetDtos.BudgetRequest;
import com.moneytracker.budget.BudgetDtos.BudgetStatus;
import com.moneytracker.budget.BudgetDtos.BudgetView;
import com.moneytracker.common.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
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
@RequestMapping("/api/v1/budgets")
@Tag(name = "Budgets")
@SecurityRequirement(name = "bearer")
class BudgetController {

    private final BudgetService service;

    BudgetController(BudgetService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('budget:read')")
    List<BudgetView> list() {
        return service.list(CurrentUser.id());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('budget:write')")
    @Operation(summary = "Create a weekly, monthly or yearly budget for a category or for all spending")
    BudgetView create(@Valid @RequestBody BudgetRequest req) {
        return service.create(CurrentUser.id(), req);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('budget:write')")
    BudgetView update(@PathVariable UUID id, @Valid @RequestBody BudgetRequest req) {
        return service.update(CurrentUser.id(), id, req);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('budget:write')")
    void delete(@PathVariable UUID id) {
        service.delete(CurrentUser.id(), id);
    }

    @GetMapping("/status")
    @PreAuthorize("hasAuthority('budget:read')")
    @Operation(summary = "Spent versus limit for every active budget, for the period containing date (default today)")
    List<BudgetStatus> statusAll(@RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return service.statusAll(CurrentUser.id(), date);
    }

    @GetMapping("/{id}/status")
    @PreAuthorize("hasAuthority('budget:read')")
    BudgetStatus status(@PathVariable UUID id, @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return service.status(CurrentUser.id(), id, date);
    }
}
