package com.moneytracker.common.web;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Request limits under {@code app.rate-limit}, counted per client IP in one-minute windows.
 *
 * @param enabled       turn the limiter off entirely
 * @param authPerMinute requests a minute to each sign-in, sign-up and password endpoint, per IP and endpoint
 * @param apiPerMinute  requests a minute to the rest of the API, per IP
 * @param authPaths     path prefixes that use the stricter auth limit
 */
@ConfigurationProperties(prefix = "app.rate-limit")
public record RateLimitProperties(boolean enabled, int authPerMinute, int apiPerMinute, List<String> authPaths) {

    public RateLimitProperties {
        authPerMinute = authPerMinute <= 0 ? 10 : authPerMinute;
        apiPerMinute = apiPerMinute <= 0 ? 300 : apiPerMinute;
        authPaths = authPaths == null || authPaths.isEmpty() ? List.of("/api/v1/auth/") : authPaths;
    }
}
