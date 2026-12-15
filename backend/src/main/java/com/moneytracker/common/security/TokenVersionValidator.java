package com.moneytracker.common.security;

import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/**
 * Rejects an access token when the user is no longer active, or when their token version has moved on
 * (password change, "log out everywhere", role change), so old tokens stop working at once.
 */
@Component
class TokenVersionValidator implements OAuth2TokenValidator<Jwt> {

    private static final OAuth2Error REVOKED = new OAuth2Error("invalid_token", "Token has been revoked", null);

    private final JdbcTemplate jdbc;

    TokenVersionValidator(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public OAuth2TokenValidatorResult validate(Jwt jwt) {
        UUID userId;
        try {
            userId = UUID.fromString(jwt.getSubject());
        } catch (RuntimeException e) {
            return OAuth2TokenValidatorResult.failure(REVOKED);
        }
        Number claimed = jwt.getClaim(JwtClaims.TOKEN_VERSION);
        List<Integer> current = jdbc.queryForList(
                "SELECT token_version FROM users WHERE id = ? AND status = 'ACTIVE' AND deleted_at IS NULL",
                Integer.class, userId);
        if (claimed == null || current.isEmpty() || current.getFirst() != claimed.intValue()) {
            return OAuth2TokenValidatorResult.failure(REVOKED);
        }
        return OAuth2TokenValidatorResult.success();
    }
}
