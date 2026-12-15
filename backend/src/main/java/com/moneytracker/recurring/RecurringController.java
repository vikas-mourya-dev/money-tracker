package com.moneytracker.recurring;

import java.util.List;
import java.util.UUID;

import com.moneytracker.common.security.CurrentUser;
import com.moneytracker.recurring.RecurringDtos.RecurringRequest;
import com.moneytracker.recurring.RecurringDtos.RecurringView;
import com.moneytracker.recurring.RecurringDtos.UpcomingOccurrence;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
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
@RequestMapping("/api/v1/recurring")
@Tag(name = "Recurring")
@SecurityRequirement(name = "bearer")
@Validated
class RecurringController {

    private final RecurringService service;

    RecurringController(RecurringService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('transaction:read')")
    List<RecurringView> list() {
        return service.list(CurrentUser.id());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('transaction:read')")
    RecurringView get(@PathVariable UUID id) {
        return service.get(CurrentUser.id(), id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('transaction:write')")
    @Operation(summary = "Create a repeating income, expense or transfer, such as rent or salary")
    RecurringView create(@Valid @RequestBody RecurringRequest req) {
        return service.create(CurrentUser.id(), req);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('transaction:write')")
    @Operation(summary = "Change, pause (active=false) or resume a rule")
    RecurringView update(@PathVariable UUID id, @Valid @RequestBody RecurringRequest req) {
        return service.update(CurrentUser.id(), id, req);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('transaction:write')")
    void delete(@PathVariable UUID id) {
        service.delete(CurrentUser.id(), id);
    }

    @GetMapping("/upcoming")
    @PreAuthorize("hasAuthority('transaction:read')")
    @Operation(summary = "Projected occurrences over the next days (default 30)")
    List<UpcomingOccurrence> upcoming(@RequestParam(defaultValue = "30") @Min(1) @Max(366) int days) {
        return service.upcoming(CurrentUser.id(), days);
    }
}
