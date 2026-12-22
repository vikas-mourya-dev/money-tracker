package com.moneytracker.common.web;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.io.IOException;
import java.time.Clock;

import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Limits requests per client IP, before authentication, so password guessing and floods are cut off cheaply.
 * Sign-in endpoints are limited per endpoint and IP; the rest of the API per IP. Answers 429 with Retry-After.
 * The client IP is the socket address, or X-Forwarded-For when {@code server.forward-headers-strategy} trusts it.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
@EnableConfigurationProperties(RateLimitProperties.class)
class RateLimitFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(RateLimitFilter.class);

    private final RateLimitProperties props;
    private final RateLimiter limiter = new RateLimiter(Clock.systemUTC());

    RateLimitFilter(RateLimitProperties props) {
        this.props = props;
    }

    /** The path inside the app: without the context path, such as /money-tracker on Tomcat. */
    private static String path(HttpServletRequest request) {
        return request.getRequestURI().substring(request.getContextPath().length());
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !props.enabled() || !path(request).startsWith("/api/")
                || "OPTIONS".equalsIgnoreCase(request.getMethod());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = path(request);
        String ip = request.getRemoteAddr();
        boolean auth = props.authPaths().stream().anyMatch(path::startsWith);
        RateLimiter.Decision d = auth
                ? limiter.check("auth|" + ip + "|" + path, props.authPerMinute())
                : limiter.check("api|" + ip, props.apiPerMinute());
        if (!d.allowed()) {
            log.warn("Rate limit hit: {} {} from {} ({} requests a minute allowed)", request.getMethod(), path, ip,
                    auth ? props.authPerMinute() : props.apiPerMinute());
            response.setStatus(429);
            response.setHeader("Retry-After", Long.toString(d.retryAfterSeconds()));
            response.setContentType("application/problem+json");
            response.getWriter().write("""
                    {"type":"https://moneytracker.app/problems/rate-limited","title":"Too Many Requests","status":429,\
                    "detail":"Too many requests. Try again in %d seconds.","code":"rate-limited"}"""
                    .formatted(d.retryAfterSeconds()));
            return;
        }
        response.setHeader("X-RateLimit-Remaining", Integer.toString(d.remaining()));
        chain.doFilter(request, response);
    }
}
