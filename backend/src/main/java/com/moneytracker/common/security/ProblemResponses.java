package com.moneytracker.common.security;

import java.io.IOException;

import jakarta.servlet.http.HttpServletResponse;

final class ProblemResponses {

    private ProblemResponses() {
    }

    static void write(HttpServletResponse response, int status, String code, String title, String detail)
            throws IOException {
        response.setStatus(status);
        response.setContentType("application/problem+json");
        response.getWriter().write("""
                {"type":"https://moneytracker.app/problems/%s","title":"%s","status":%d,"detail":"%s","code":"%s"}"""
                .formatted(code, title, status, detail, code));
    }
}
