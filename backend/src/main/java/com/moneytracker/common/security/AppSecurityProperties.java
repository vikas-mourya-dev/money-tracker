package com.moneytracker.common.security;

import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Security settings under {@code app.security}.
 *
 * @param jwtIssuer          issuer claim written into and required on access tokens
 * @param jwtPrivateKey      RSA private key, PKCS#8 PEM; empty in dev means a throwaway key is generated at startup
 * @param jwtPublicKey       RSA public key, X.509 PEM, matching the private key
 * @param accessTokenTtl     lifetime of an access token
 * @param refreshTokenTtl    lifetime of a refresh token
 * @param maxFailedLogins    failed password attempts before a temporary lockout
 * @param lockoutDuration    how long the lockout lasts
 * @param googleClientIds    OAuth client ids whose Google ID tokens are accepted (the web client id the Android app uses)
 * @param adminEmails        accounts with these emails are given the ADMIN role
 * @param corsAllowedOrigins browser origins allowed to call the API
 */
@ConfigurationProperties(prefix = "app.security")
public record AppSecurityProperties(
        String jwtIssuer,
        String jwtPrivateKey,
        String jwtPublicKey,
        Duration accessTokenTtl,
        Duration refreshTokenTtl,
        int maxFailedLogins,
        Duration lockoutDuration,
        List<String> googleClientIds,
        List<String> adminEmails,
        List<String> corsAllowedOrigins) {

    public AppSecurityProperties {
        jwtIssuer = jwtIssuer == null || jwtIssuer.isBlank() ? "money-tracker" : jwtIssuer;
        accessTokenTtl = accessTokenTtl == null ? Duration.ofMinutes(15) : accessTokenTtl;
        refreshTokenTtl = refreshTokenTtl == null ? Duration.ofDays(30) : refreshTokenTtl;
        maxFailedLogins = maxFailedLogins <= 0 ? 5 : maxFailedLogins;
        lockoutDuration = lockoutDuration == null ? Duration.ofMinutes(15) : lockoutDuration;
        googleClientIds = googleClientIds == null ? List.of() : googleClientIds.stream().filter(s -> !s.isBlank()).toList();
        adminEmails = adminEmails == null ? List.of()
                : adminEmails.stream().filter(s -> !s.isBlank()).map(String::toLowerCase).toList();
        corsAllowedOrigins = corsAllowedOrigins == null ? List.of() : corsAllowedOrigins;
    }
}
