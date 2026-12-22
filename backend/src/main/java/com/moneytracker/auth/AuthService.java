package com.moneytracker.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.moneytracker.auth.AuthDtos.AuthResponse;
import com.moneytracker.auth.AuthDtos.AuthUser;
import com.moneytracker.common.audit.AuditService;
import com.moneytracker.common.error.ApiException;
import com.moneytracker.common.security.AppSecurityProperties;
import com.moneytracker.common.security.TokenHasher;
import com.moneytracker.notification.EmailType;
import com.moneytracker.notification.NotificationService;
import com.moneytracker.user.User;
import com.moneytracker.user.UserAccountService;
import com.moneytracker.user.UserIdentity;
import com.moneytracker.user.UserIdentityRepository;
import com.moneytracker.user.UserRepository;
import com.moneytracker.user.UserStatus;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    static final Duration VERIFY_TTL = Duration.ofHours(24);
    static final Duration RESET_TTL = Duration.ofMinutes(10);
    static final int RESET_MAX_TRIES = 5;
    /** Codes one account can get in a day, so nobody can keep guessing or flood an inbox. */
    static final int RESET_CODES_PER_DAY = 5;
    private static final java.security.SecureRandom CODES = new java.security.SecureRandom();
    private static final Duration RESEND_COOLDOWN = Duration.ofMinutes(1);
    private static final String INVALID_CREDENTIALS = "Email or password is incorrect.";

    private final UserRepository users;
    private final UserIdentityRepository identities;
    private final UserAccountService accounts;
    private final RefreshTokenRepository refreshTokens;
    private final VerificationTokenRepository verificationTokens;
    private final AccessTokenService accessTokens;
    private final GoogleIdTokenVerifier google;
    private final PasswordEncoder passwordEncoder;
    private final NotificationService notifications;
    private final AuditService audit;
    private final AppSecurityProperties props;
    private final LinkProperties links;
    private final NewDeviceAlert newDeviceAlert;

    AuthService(UserRepository users, UserIdentityRepository identities, UserAccountService accounts,
            RefreshTokenRepository refreshTokens, VerificationTokenRepository verificationTokens,
            AccessTokenService accessTokens, GoogleIdTokenVerifier google, PasswordEncoder passwordEncoder,
            NotificationService notifications, AuditService audit, AppSecurityProperties props, LinkProperties links,
            NewDeviceAlert newDeviceAlert) {
        this.users = users;
        this.identities = identities;
        this.accounts = accounts;
        this.refreshTokens = refreshTokens;
        this.verificationTokens = verificationTokens;
        this.accessTokens = accessTokens;
        this.google = google;
        this.passwordEncoder = passwordEncoder;
        this.notifications = notifications;
        this.audit = audit;
        this.props = props;
        this.links = links;
        this.newDeviceAlert = newDeviceAlert;
    }

    // ---------- sign-up and login ----------

    @Transactional
    public AuthResponse signup(String email, String password, String fullName, String deviceName) {
        if (users.findActiveByEmail(email.trim()).isPresent()) {
            throw ApiException.conflict("email-taken", "An account with this email already exists. Try logging in.");
        }
        User user = accounts.create(email, fullName, passwordEncoder.encode(password), false);
        sendVerificationEmail(user);
        audit.record(user.getId(), "SIGNUP", "user", user.getId(), Map.of("method", "password"));
        return issueTokens(user, UUID.randomUUID(), deviceName);
    }

    @Transactional(noRollbackFor = ApiException.class)
    public AuthResponse login(String email, String password, String deviceName) {
        Instant now = Instant.now();
        User user = users.findActiveByEmail(email.trim()).orElseThrow(() -> {
            log.info("Login failed: no active account for that email");
            return ApiException.unauthorized("invalid-credentials", INVALID_CREDENTIALS);
        });
        if (user.getStatus() == UserStatus.DISABLED) {
            throw ApiException.forbidden("account-disabled", "This account has been disabled.");
        }
        if (user.isLockedAt(now)) {
            log.info("Login refused: user {} is locked until {}", user.getId(), user.getLockedUntil());
            throw new ApiException(HttpStatus.LOCKED, "account-locked",
                    "Too many failed attempts. Try again after " + user.getLockedUntil() + ".");
        }
        if (user.getPasswordHash() == null || !passwordEncoder.matches(password, user.getPasswordHash())) {
            log.info("Login failed: wrong password for user {} (attempt {})", user.getId(), user.getFailedLogins() + 1);
            registerFailedLogin(user, now);
            throw ApiException.unauthorized("invalid-credentials", INVALID_CREDENTIALS);
        }
        user.setFailedLogins(0);
        user.setLockedUntil(null);
        user.setLastLoginAt(now);
        audit.record(user.getId(), "LOGIN", "user", user.getId(), Map.of("method", "password"));
        newDeviceAlert.check(user, deviceName, "email and password");
        return issueTokens(user, UUID.randomUUID(), deviceName);
    }

    private void registerFailedLogin(User user, Instant now) {
        int failed = user.getFailedLogins() + 1;
        if (failed >= props.maxFailedLogins()) {
            user.setLockedUntil(now.plus(props.lockoutDuration()));
            user.setFailedLogins(0);
            audit.record(user.getId(), "ACCOUNT_LOCKED", "user", user.getId(), Map.of("failedAttempts", failed));
        } else {
            user.setFailedLogins(failed);
        }
        users.save(user);
    }

    /**
     * Signs in with a Google ID token: finds the linked account, else links to an existing account with the same
     * verified email, else creates a new account.
     */
    @Transactional
    public AuthResponse loginWithGoogle(String idToken, String deviceName) {
        GoogleIdTokenVerifier.GoogleUser g = google.verify(idToken);
        if (!g.emailVerified() || g.email() == null) {
            throw ApiException.unauthorized("google-email-unverified", "Your Google email address is not verified.");
        }
        Optional<UserIdentity> identity = identities.findByProviderAndProviderSubject(UserIdentity.GOOGLE, g.subject());
        User user;
        String method;
        if (identity.isPresent()) {
            user = users.findActiveById(identity.get().getUserId())
                    .orElseThrow(() -> ApiException.unauthorized("invalid-credentials", "This account no longer exists."));
            method = "google";
        } else {
            Optional<User> byEmail = users.findActiveByEmail(g.email());
            if (byEmail.isPresent()) {
                user = byEmail.get();
                user.setEmailVerified(true);
                method = "google-linked";
            } else {
                String name = g.name() == null || g.name().isBlank() ? g.email().split("@")[0] : g.name();
                user = accounts.create(g.email(), name, null, true);
                method = "google-signup";
            }
            identities.save(new UserIdentity(user.getId(), UserIdentity.GOOGLE, g.subject(), g.email().toLowerCase()));
        }
        if (user.getStatus() == UserStatus.DISABLED) {
            throw ApiException.forbidden("account-disabled", "This account has been disabled.");
        }
        user.setLastLoginAt(Instant.now());
        audit.record(user.getId(), "LOGIN", "user", user.getId(), Map.of("method", method));
        newDeviceAlert.check(user, deviceName, "Google");
        return issueTokens(user, UUID.randomUUID(), deviceName);
    }

    // ---------- tokens ----------

    /** Swaps a refresh token for a new pair. Reusing an already-rotated token revokes that whole login. */
    @Transactional(noRollbackFor = ApiException.class)
    public AuthResponse refresh(String rawRefreshToken) {
        Instant now = Instant.now();
        RefreshToken token = refreshTokens.findByTokenHash(TokenHasher.hash(rawRefreshToken))
                .orElseThrow(() -> ApiException.unauthorized("invalid-refresh-token", "Please log in again."));
        if (token.isRevoked()) {
            refreshTokens.revokeFamily(token.getFamilyId(), now);
            audit.record(token.getUserId(), "REFRESH_TOKEN_REUSED", "user", token.getUserId(), null);
            throw ApiException.unauthorized("invalid-refresh-token", "Please log in again.");
        }
        if (token.isExpiredAt(now)) {
            throw ApiException.unauthorized("invalid-refresh-token", "Please log in again.");
        }
        User user = users.findActiveById(token.getUserId())
                .filter(u -> u.getStatus() == UserStatus.ACTIVE)
                .orElseThrow(() -> ApiException.unauthorized("invalid-refresh-token", "Please log in again."));
        token.revoke(now);
        return issueTokens(user, token.getFamilyId(), token.getDeviceName());
    }

    @Transactional
    public void logout(String rawRefreshToken) {
        refreshTokens.findByTokenHash(TokenHasher.hash(rawRefreshToken))
                .ifPresent(t -> refreshTokens.revokeFamily(t.getFamilyId(), Instant.now()));
    }

    /** Signs the user out on every device: revokes refresh tokens and invalidates access tokens. */
    @Transactional
    public void logoutEverywhere(UUID userId) {
        User user = users.findActiveById(userId).orElseThrow();
        user.bumpTokenVersion();
        refreshTokens.revokeAllForUser(userId, Instant.now());
        audit.record(userId, "LOGOUT_ALL", "user", userId, null);
    }

    @Transactional
    public AuthResponse issueTokens(User user, UUID familyId, String deviceName) {
        Instant now = Instant.now();
        String access = accessTokens.issue(user, now);
        String refresh = TokenHasher.newToken();
        Instant refreshExpiry = now.plus(props.refreshTokenTtl());
        refreshTokens.save(new RefreshToken(user.getId(), TokenHasher.hash(refresh), familyId,
                deviceName, refreshExpiry));
        return new AuthResponse(access, now.plus(props.accessTokenTtl()), refresh, refreshExpiry, "Bearer",
                new AuthUser(user.getId(), user.getEmail(), user.getFullName(), user.isEmailVerified(),
                        user.roleNames()));
    }

    // ---------- email verification ----------

    @Transactional
    public void verifyEmail(String rawToken) {
        Instant now = Instant.now();
        VerificationToken token = verificationTokens
                .findByTokenHashAndType(TokenHasher.hash(rawToken), VerificationToken.EMAIL_VERIFY)
                .filter(t -> t.isUsableAt(now))
                .orElseThrow(() -> ApiException.badRequest("invalid-token", "This link is invalid or has expired."));
        token.use(now);
        users.findActiveById(token.getUserId()).ifPresent(u -> {
            u.setEmailVerified(true);
            audit.record(u.getId(), "EMAIL_VERIFIED", "user", u.getId(), null);
        });
    }

    @Transactional
    public void resendVerification(UUID userId) {
        User user = users.findActiveById(userId).orElseThrow();
        if (user.isEmailVerified()) {
            throw ApiException.badRequest("already-verified", "Your email is already verified.");
        }
        if (verificationTokens.existsByUserIdAndTypeAndCreatedAtAfter(userId, VerificationToken.EMAIL_VERIFY,
                Instant.now().minus(RESEND_COOLDOWN))) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "too-soon", "Please wait a minute before asking again.");
        }
        sendVerificationEmail(user);
    }

    private void sendVerificationEmail(User user) {
        Instant now = Instant.now();
        verificationTokens.invalidateAll(user.getId(), VerificationToken.EMAIL_VERIFY, now);
        String raw = TokenHasher.newToken();
        verificationTokens.save(new VerificationToken(user.getId(), VerificationToken.EMAIL_VERIFY,
                TokenHasher.hash(raw), now.plus(VERIFY_TTL)));
        notifications.queueEmail(user.getId(), user.getEmail(), EmailType.VERIFY_EMAIL,
                secretVars(user, raw, links.verifyEmailUrl()));
    }

    // ---------- password reset and change ----------

    /**
     * Emails a 6-digit reset code if an active account has this email. Always succeeds from the
     * caller's view, so it never reveals which emails have accounts. A new code replaces the old one;
     * asking again within a minute, or after five codes in a day, sends nothing more.
     */
    @Transactional
    public void forgotPassword(String email) {
        users.findActiveByEmail(email.trim())
                .filter(u -> u.getStatus() != UserStatus.DISABLED)
                .ifPresent(user -> {
                    Instant now = Instant.now();
                    if (verificationTokens.existsByUserIdAndTypeAndCreatedAtAfter(
                            user.getId(), VerificationToken.PASSWORD_RESET, now.minus(RESEND_COOLDOWN))
                            || verificationTokens.countByUserIdAndTypeAndCreatedAtAfter(user.getId(),
                                    VerificationToken.PASSWORD_RESET, now.minus(Duration.ofDays(1))) >= RESET_CODES_PER_DAY) {
                        return;
                    }
                    verificationTokens.invalidateAll(user.getId(), VerificationToken.PASSWORD_RESET, now);
                    String code = String.format("%06d", CODES.nextInt(1_000_000));
                    verificationTokens.save(new VerificationToken(user.getId(), VerificationToken.PASSWORD_RESET,
                            resetHash(user.getId(), code), now.plus(RESET_TTL)));
                    Map<String, Object> vars = new HashMap<>();
                    vars.put("name", user.getFullName());
                    vars.put("minutes", RESET_TTL.toMinutes());
                    vars.put(NotificationService.SECRET_PREFIX + "code", code);
                    notifications.queueEmail(user.getId(), user.getEmail(), EmailType.PASSWORD_RESET, vars);
                    audit.record(user.getId(), "PASSWORD_RESET_REQUESTED", "user", user.getId(), null);
                });
    }

    /** Sets a new password with the emailed code. Five wrong codes and the code stops working. */
    @Transactional(noRollbackFor = ApiException.class)
    public void resetPassword(String email, String code, String newPassword) {
        Instant now = Instant.now();
        ApiException invalid = ApiException.badRequest("invalid-code", "That code is wrong or has expired. Ask for a new one.");
        User user = users.findActiveByEmail(email.trim()).orElseThrow(() -> invalid);
        VerificationToken token = verificationTokens
                .findFirstByUserIdAndTypeAndUsedAtIsNullOrderByCreatedAtDesc(user.getId(), VerificationToken.PASSWORD_RESET)
                .filter(t -> t.isUsableAt(now))
                .orElseThrow(() -> invalid);
        if (!java.security.MessageDigest.isEqual(token.getTokenHash().getBytes(java.nio.charset.StandardCharsets.UTF_8),
                resetHash(user.getId(), code.trim()).getBytes(java.nio.charset.StandardCharsets.UTF_8))) {
            token.failedAttempt(RESET_MAX_TRIES, now);
            throw invalid;
        }
        token.use(now);
        applyNewPassword(user, newPassword);
        user.setEmailVerified(true); // they proved they can read this inbox
        user.setFailedLogins(0);
        user.setLockedUntil(null);
        audit.record(user.getId(), "PASSWORD_RESET", "user", user.getId(), null);
    }

    /** Codes are short, so the user id goes into the hash: the same code for two people never clashes. */
    private static String resetHash(UUID userId, String code) {
        return TokenHasher.hash("reset:" + userId + ":" + code);
    }

    /** Changes the password of a signed-in user and returns fresh tokens for this device. */
    @Transactional
    public AuthResponse changePassword(UUID userId, String currentPassword, String newPassword, String deviceName) {
        User user = users.findActiveById(userId).orElseThrow();
        if (user.getPasswordHash() != null
                && (currentPassword == null || !passwordEncoder.matches(currentPassword, user.getPasswordHash()))) {
            throw ApiException.badRequest("wrong-password", "Your current password is incorrect.");
        }
        applyNewPassword(user, newPassword);
        audit.record(userId, "PASSWORD_CHANGED", "user", userId, null);
        users.flush();
        return issueTokens(user, UUID.randomUUID(), deviceName);
    }

    private void applyNewPassword(User user, String newPassword) {
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        user.bumpTokenVersion();
        refreshTokens.revokeAllForUser(user.getId(), Instant.now());
        notifications.queueEmail(user.getId(), user.getEmail(), EmailType.PASSWORD_CHANGED,
                Map.of("name", user.getFullName()));
    }

    private static Map<String, Object> secretVars(User user, String rawToken, String urlTemplate) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("name", user.getFullName());
        vars.put(NotificationService.SECRET_PREFIX + "token", rawToken);
        vars.put(NotificationService.SECRET_PREFIX + "link", urlTemplate.replace("{token}", rawToken));
        return vars;
    }
}
