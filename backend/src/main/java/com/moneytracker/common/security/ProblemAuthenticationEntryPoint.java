package com.moneytracker.common.security;

import java.io.IOException;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;

/** 401 in the same problem-details shape as every other error. */
class ProblemAuthenticationEntryPoint implements AuthenticationEntryPoint {

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response, AuthenticationException ex)
            throws IOException {
        // Why the token was refused (expired, bad signature, revoked...), for the log only.
        org.slf4j.LoggerFactory.getLogger(ProblemAuthenticationEntryPoint.class)
                .info("401 on {} {}: {}", request.getMethod(), request.getRequestURI(), ex.getMessage());
        ProblemResponses.write(response, 401, "unauthorized", "Unauthorized",
                "A valid access token is required.");
    }
}
