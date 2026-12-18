package com.moneytracker.auth;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonInclude;
import javax.validation.constraints.Email;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;

/** Request and response bodies for /api/v1/auth. */
final class AuthDtos {

    private AuthDtos() {
    }

    record SignupRequest(
            @NotBlank @Email @Size(max = 320) String email,
            @NotBlank @Size(min = 8, max = 72, message = "must be 8 to 72 characters") String password,
            @NotBlank @Size(max = 150) String fullName,
            @Size(max = 120) String deviceName) {
    }

    record LoginRequest(
            @NotBlank @Email String email,
            @NotBlank String password,
            @Size(max = 120) String deviceName) {
    }

    record GoogleLoginRequest(@NotBlank String idToken, @Size(max = 120) String deviceName) {
    }

    record RefreshRequest(@NotBlank String refreshToken) {
    }

    record TokenRequest(@NotBlank String token) {
    }

    record ForgotPasswordRequest(@NotBlank @Email String email) {
    }

    /** The 6-digit code from the email, for the account with that email. */
    record ResetPasswordRequest(
            @NotBlank @Email String email,
            @NotBlank @javax.validation.constraints.Pattern(regexp = "\\d{6}", message = "must be the 6-digit code") String code,
            @NotBlank @Size(min = 8, max = 72, message = "must be 8 to 72 characters") String newPassword) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record AuthResponse(
            String accessToken,
            Instant accessTokenExpiresAt,
            String refreshToken,
            Instant refreshTokenExpiresAt,
            String tokenType,
            AuthUser user) {
    }

    record AuthUser(UUID id, String email, String fullName, boolean emailVerified, Set<String> roles) {
    }

    record MessageResponse(String message) {
    }
}
