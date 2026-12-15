package com.moneytracker.support;

import java.util.List;
import java.util.UUID;

import com.moneytracker.common.security.CurrentUser;
import com.moneytracker.support.SupportService.Created;
import com.moneytracker.support.SupportService.Status;
import com.moneytracker.support.SupportService.TicketRequest;
import com.moneytracker.support.SupportService.TicketView;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Support")
@SecurityRequirement(name = "bearer")
@Validated
class SupportController {

    private final SupportService service;

    SupportController(SupportService service) {
        this.service = service;
    }

    @PostMapping("/api/v1/support/tickets")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Send a question, bug report or idea from the app; admins get an email")
    Created create(@RequestBody @Valid TicketRequest request) {
        return service.create(CurrentUser.id(), request);
    }

    @GetMapping("/api/v1/support/tickets")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Your own tickets, newest first")
    List<TicketView> mine() {
        return service.mine(CurrentUser.id());
    }

    @GetMapping("/api/v1/admin/support/tickets")
    @PreAuthorize("hasAuthority('support:manage')")
    @Operation(summary = "All tickets, newest first (logs only in the single-ticket view)")
    List<TicketView> list(@RequestParam(required = false) Status status,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "50") @Min(1) @Max(200) int size) {
        return service.list(status, page, size);
    }

    @GetMapping("/api/v1/admin/support/tickets/{id}")
    @PreAuthorize("hasAuthority('support:manage')")
    @Operation(summary = "One ticket, with its logs")
    TicketView get(@PathVariable UUID id) {
        return service.get(id);
    }

    record StatusRequest(@NotNull Status status) {
    }

    @PatchMapping("/api/v1/admin/support/tickets/{id}")
    @PreAuthorize("hasAuthority('support:manage')")
    @Operation(summary = "Close or reopen a ticket")
    TicketView setStatus(@PathVariable UUID id, @RequestBody @Valid StatusRequest request) {
        return service.setStatus(id, request.status());
    }
}
