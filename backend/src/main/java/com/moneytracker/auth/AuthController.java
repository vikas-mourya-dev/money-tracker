package com.moneytracker.auth;

import com.moneytracker.auth.AuthDtos.AuthResponse;
import com.moneytracker.auth.AuthDtos.ForgotPasswordRequest;
import com.moneytracker.auth.AuthDtos.GoogleLoginRequest;
import com.moneytracker.auth.AuthDtos.LoginRequest;
import com.moneytracker.auth.AuthDtos.MessageResponse;
import com.moneytracker.auth.AuthDtos.RefreshRequest;
import com.moneytracker.auth.AuthDtos.ResetPasswordRequest;
import com.moneytracker.auth.AuthDtos.SignupRequest;
import com.moneytracker.auth.AuthDtos.TokenRequest;
import com.moneytracker.common.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import javax.validation.Valid;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Auth")
@EnableConfigurationProperties(LinkProperties.class)
class AuthController {

    private final AuthService auth;

    AuthController(AuthService auth) {
        this.auth = auth;
    }

    @PostMapping("/signup")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create an account with email and password; sends a verification email")
    AuthResponse signup(@Valid @RequestBody SignupRequest req) {
        return auth.signup(req.email(), req.password(), req.fullName(), req.deviceName());
    }

    @PostMapping("/login")
    @Operation(summary = "Log in with email and password")
    AuthResponse login(@Valid @RequestBody LoginRequest req) {
        return auth.login(req.email(), req.password(), req.deviceName());
    }

    @PostMapping("/google")
    @Operation(summary = "Sign in with a Google ID token from the Android app")
    AuthResponse google(@Valid @RequestBody GoogleLoginRequest req) {
        return auth.loginWithGoogle(req.idToken(), req.deviceName());
    }

    @PostMapping("/refresh")
    @Operation(summary = "Swap a refresh token for a new access and refresh token")
    AuthResponse refresh(@Valid @RequestBody RefreshRequest req) {
        return auth.refresh(req.refreshToken());
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Revoke this device's refresh token")
    void logout(@Valid @RequestBody RefreshRequest req) {
        auth.logout(req.refreshToken());
    }

    @PostMapping("/logout-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Sign out on every device")
    void logoutAll() {
        auth.logoutEverywhere(CurrentUser.id());
    }

    @PostMapping("/verify-email")
    @Operation(summary = "Verify an email address with the code from the email")
    MessageResponse verifyEmail(@Valid @RequestBody TokenRequest req) {
        auth.verifyEmail(req.token());
        return new MessageResponse("Your email is verified.");
    }

    @GetMapping("/verify-email")
    @Operation(summary = "Verify an email address from the link in the email")
    MessageResponse verifyEmailLink(@RequestParam String token) {
        auth.verifyEmail(token);
        return new MessageResponse("Your email is verified. You can return to the app.");
    }

    @PostMapping("/resend-verification")
    @Operation(summary = "Send the verification email again")
    MessageResponse resendVerification() {
        auth.resendVerification(CurrentUser.id());
        return new MessageResponse("Verification email sent.");
    }

    @PostMapping("/forgot-password")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "Email a 6-digit password reset code, if the account exists")
    MessageResponse forgotPassword(@Valid @RequestBody ForgotPasswordRequest req) {
        auth.forgotPassword(req.email());
        return new MessageResponse("If an account exists for that email, we've sent it a 6-digit code.");
    }

    @PostMapping("/reset-password")
    @Operation(summary = "Set a new password with the emailed 6-digit code")
    MessageResponse resetPassword(@Valid @RequestBody ResetPasswordRequest req) {
        auth.resetPassword(req.email(), req.code(), req.newPassword());
        return new MessageResponse("Your password has been reset. Please log in.");
    }
}
