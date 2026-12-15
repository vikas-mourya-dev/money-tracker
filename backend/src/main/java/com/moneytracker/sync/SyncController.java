package com.moneytracker.sync;

import com.moneytracker.common.security.CurrentUser;
import com.moneytracker.sync.SyncDtos.GuestImportRequest;
import com.moneytracker.sync.SyncDtos.PullResponse;
import com.moneytracker.sync.SyncDtos.PushRequest;
import com.moneytracker.sync.SyncDtos.PushResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Sync")
@SecurityRequirement(name = "bearer")
class SyncController {

    private final SyncService service;

    SyncController(SyncService service) {
        this.service = service;
    }

    @PostMapping("/sync/push")
    @PreAuthorize("hasAuthority('transaction:write')")
    @Operation(summary = "Send local changes to accounts, categories and transactions",
            description = "Each item carries the server version the app last saw (0 if new). Answers, per item, "
                    + "ACCEPTED, CONFLICT or REJECTED with the server's current row and version.")
    PushResponse push(@RequestBody @Valid PushRequest request) {
        return service.push(CurrentUser.id(), request);
    }

    @GetMapping("/sync/pull")
    @PreAuthorize("hasAuthority('transaction:read')")
    @Operation(summary = "Everything changed since the cursor, deletes included",
            description = "Leave out the cursor for a first full download. Keep pulling while hasMore is true.")
    PullResponse pull(@RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "500") int limit) {
        return service.pull(CurrentUser.id(), cursor, limit);
    }

    @PostMapping("/import/guest")
    @PreAuthorize("hasAuthority('transaction:write')")
    @Operation(summary = "Move a guest's data into the signed-in account",
            description = "Creates every item with its own id. Safe to repeat: items already imported answer "
                    + "EXISTING. Names that are taken get \" (phone)\" added. No alerts or emails are sent.")
    PushResponse importGuest(@RequestBody @Valid GuestImportRequest request) {
        return service.importGuest(CurrentUser.id(), request.asPush());
    }
}
