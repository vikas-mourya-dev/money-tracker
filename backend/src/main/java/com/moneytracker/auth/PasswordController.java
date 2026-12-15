package com.moneytracker.auth;

import com.moneytracker.auth.AuthDtos.AuthResponse;
import com.moneytracker.common.security.CurrentUser;
import com.moneytracker.user.UserDtos.ChangePasswordRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Me")
@SecurityRequirement(name = "bearer")
class PasswordController {

    private final AuthService auth;

    PasswordController(AuthService auth) {
        this.auth = auth;
    }

    @PutMapping("/api/v1/me/password")
    @Operation(summary = "Change or set a password; signs out other devices and returns new tokens")
    AuthResponse change(@Valid @RequestBody ChangePasswordRequest req) {
        return auth.changePassword(CurrentUser.id(), req.currentPassword(), req.newPassword(), req.deviceName());
    }
}
