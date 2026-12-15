package com.moneytracker.user;

import java.util.List;
import java.util.UUID;

import com.moneytracker.common.security.CurrentUser;
import com.moneytracker.user.UserDtos.AdminUpdateUserRequest;
import com.moneytracker.user.UserDtos.AdminUserView;
import com.moneytracker.user.UserDtos.AuditEntry;
import com.moneytracker.user.UserDtos.PageResponse;
import com.moneytracker.user.UserDtos.RoleView;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin")
@Tag(name = "Admin")
@SecurityRequirement(name = "bearer")
@Validated
class AdminController {

    private final AdminService admin;

    AdminController(AdminService admin) {
        this.admin = admin;
    }

    @GetMapping("/users")
    @PreAuthorize("hasAuthority('user:read')")
    @Operation(summary = "List users, optionally searching by email or name")
    PageResponse<AdminUserView> users(@RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return admin.listUsers(q, page, size);
    }

    @PatchMapping("/users/{id}")
    @PreAuthorize("hasAuthority('user:manage')")
    @Operation(summary = "Change a user's status or roles, or lift a lockout")
    AdminUserView updateUser(@PathVariable UUID id, @Valid @RequestBody AdminUpdateUserRequest req) {
        return admin.updateUser(CurrentUser.id(), id, req);
    }

    @GetMapping("/roles")
    @PreAuthorize("hasAuthority('user:read')")
    @Operation(summary = "Roles and their permissions")
    List<RoleView> roles() {
        return admin.listRoles();
    }

    @GetMapping("/audit-log")
    @PreAuthorize("hasAuthority('system:read')")
    @Operation(summary = "Security and admin events, newest first")
    PageResponse<AuditEntry> auditLog(@RequestParam(required = false) UUID actorId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "50") @Min(1) @Max(200) int size) {
        return admin.auditLog(actorId, page, size);
    }
}
