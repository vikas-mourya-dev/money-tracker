package com.moneytracker.auth;

import java.util.List;
import java.util.Set;

import com.moneytracker.common.error.ApiException;
import com.moneytracker.common.security.AppSecurityProperties;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;

/**
 * Verifies Google ID tokens against Google's published keys: signature, expiry, issuer and audience
 * (one of {@code app.security.google-client-ids}).
 */
@Component
class NimbusGoogleIdTokenVerifier implements GoogleIdTokenVerifier {

    private static final String JWKS = "https://www.googleapis.com/oauth2/v3/certs";
    private static final Set<String> ISSUERS = Set.of("accounts.google.com", "https://accounts.google.com");

    private final List<String> clientIds;
    private final NimbusJwtDecoder decoder;

    NimbusGoogleIdTokenVerifier(AppSecurityProperties props) {
        this.clientIds = props.googleClientIds();
        this.decoder = NimbusJwtDecoder.withJwkSetUri(JWKS).build();
        OAuth2TokenValidator<Jwt> issuerAndAudience = jwt -> {
            String iss = jwt.getClaimAsString("iss");
            List<String> aud = jwt.getAudience();
            boolean ok = iss != null && ISSUERS.contains(iss)
                    && aud != null && aud.stream().anyMatch(clientIds::contains);
            return ok ? OAuth2TokenValidatorResult.success()
                    : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Wrong issuer or audience", null));
        };
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(new JwtTimestampValidator(), issuerAndAudience));
    }

    @Override
    public GoogleUser verify(String idToken) {
        if (clientIds.isEmpty()) {
            throw new ApiException(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE, "google-not-configured",
                    "Google sign-in is not configured on this server.");
        }
        Jwt jwt;
        try {
            jwt = decoder.decode(idToken);
        } catch (JwtException e) {
            throw ApiException.unauthorized("invalid-google-token", "The Google sign-in token is not valid.");
        }
        Boolean verified = jwt.getClaimAsBoolean("email_verified");
        return new GoogleUser(jwt.getSubject(), jwt.getClaimAsString("email"), Boolean.TRUE.equals(verified),
                jwt.getClaimAsString("name"));
    }
}
