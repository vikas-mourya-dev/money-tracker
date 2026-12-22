package com.moneytracker.common.web;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Gives every request an id: the caller's X-Request-Id when it is safe, else a new one. It is echoed in the
 * response and written to every log line as {@code requestId}, so a user's error report can be found in the logs.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestIdFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(RequestIdFilter.class);

    public static final String HEADER = "X-Request-Id";
    public static final String MDC_KEY = "requestId";
    /** Set by the JWT converter once the caller is known; shown on every log line of the request. */
    public static final String USER_KEY = "userId";
    private static final long SLOW_MS = 2000;
    private static final Pattern SAFE = Pattern.compile("[A-Za-z0-9._-]{8,64}");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String given = request.getHeader(HEADER);
        String id = given != null && SAFE.matcher(given).matches() ? given : UUID.randomUUID().toString();
        MDC.put(MDC_KEY, id);
        response.setHeader(HEADER, id);
        long start = System.nanoTime();
        try {
            chain.doFilter(request, response);
        } finally {
            logRequest(request, response, (System.nanoTime() - start) / 1_000_000);
            MDC.remove(MDC_KEY);
            MDC.remove(USER_KEY);
        }
    }

    /** One line per request: method, path, status, time and (from the MDC) the signed-in user. */
    private static void logRequest(HttpServletRequest request, HttpServletResponse response, long millis) {
        String path = request.getRequestURI();
        int status = response.getStatus();
        boolean noise = path.contains("/actuator/") || path.contains("/swagger-ui") || path.contains("/v3/api-docs");
        if (status >= 500) {
            log.error("{} {} -> {} in {} ms", request.getMethod(), path, status, millis);
        } else if (noise) {
            log.debug("{} {} -> {} in {} ms", request.getMethod(), path, status, millis);
        } else if (millis > SLOW_MS) {
            log.warn("{} {} -> {} in {} ms (slow)", request.getMethod(), path, status, millis);
        } else {
            log.info("{} {} -> {} in {} ms", request.getMethod(), path, status, millis);
        }
    }
}
