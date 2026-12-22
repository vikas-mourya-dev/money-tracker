package com.moneytracker.common.error;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Turns every error into an RFC 9457 problem-details response, so the Android app parses one error shape.
 */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);
    private static final String TYPE_BASE = "https://moneytracker.app/problems/";

    @ExceptionHandler(NotFoundException.class)
    ResponseEntity<Object> handleNotFound(NotFoundException ex) {
        log.info("404 not-found: {}", ex.getMessage());
        return send(problem(HttpStatus.NOT_FOUND, "not-found", "Not found", ex.getMessage()));
    }

    @ExceptionHandler(BusinessRuleException.class)
    ResponseEntity<Object> handleBusinessRule(BusinessRuleException ex) {
        log.info("422 {}: {}", ex.getCode(), ex.getMessage());
        ProblemDetail pd = problem(HttpStatus.UNPROCESSABLE_ENTITY, ex.getCode(), "Request breaks a rule", ex.getMessage());
        pd.setProperty("code", ex.getCode());
        return send(pd);
    }

    @ExceptionHandler(ApiException.class)
    ResponseEntity<Object> handleApi(ApiException ex) {
        if (ex.getStatus().is5xxServerError()) {
            log.error("{} {}: {}", ex.getStatus().value(), ex.getCode(), ex.getMessage(), ex);
        } else {
            log.info("{} {}: {}", ex.getStatus().value(), ex.getCode(), ex.getMessage());
        }
        ProblemDetail pd = problem(ex.getStatus(), ex.getCode(), ex.getStatus().getReasonPhrase(), ex.getMessage());
        pd.setProperty("code", ex.getCode());
        return send(pd);
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<Object> handleAccessDenied(AccessDeniedException ex) {
        log.warn("403 forbidden: missing permission ({})", ex.getMessage());
        ProblemDetail pd = problem(HttpStatus.FORBIDDEN, "forbidden", "Forbidden",
                "You do not have permission to do this.");
        pd.setProperty("code", "forbidden");
        return send(pd);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<Object> handleUnexpected(Exception ex) {
        log.error("Unhandled error", ex);
        ProblemDetail pd = problem(HttpStatus.INTERNAL_SERVER_ERROR, "internal-error", "Unexpected error",
                "Something went wrong. Please try again.");
        String requestId = org.slf4j.MDC.get(com.moneytracker.common.web.RequestIdFilter.MDC_KEY);
        if (requestId != null) {
            pd.setProperty("requestId", requestId); // quote this when reporting the problem
        }
        return send(pd);
    }

    /** Spring's own MVC errors (bad JSON, wrong method, missing parameter...) in the same shape. */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
            HttpStatus status, WebRequest request) {
        if (status.is5xxServerError()) {
            log.error("{} from Spring MVC", status.value(), ex);
        } else {
            log.info("{} {}: {}", status.value(), ex.getClass().getSimpleName(), ex.getMessage());
        }
        ProblemDetail pd = body instanceof ProblemDetail p ? p
                : problem(status, status.is4xxClientError() ? "bad-request" : "internal-error",
                        status.getReasonPhrase(), ex.getMessage());
        return ResponseEntity.status(status).headers(headers).contentType(PROBLEM).body(pd);
    }

    private static final MediaType PROBLEM = MediaType.parseMediaType("application/problem+json");

    private static ResponseEntity<Object> send(ProblemDetail pd) {
        return ResponseEntity.status(pd.getStatus()).contentType(PROBLEM).body(pd);
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
            HttpHeaders headers, HttpStatus status, WebRequest request) {
        Map<String, String> errors = new LinkedHashMap<>();
        ex.getBindingResult().getFieldErrors()
                .forEach(fe -> errors.putIfAbsent(fe.getField(), fe.getDefaultMessage()));
        log.info("400 validation-failed: {}", errors);
        ProblemDetail pd = problem(HttpStatus.BAD_REQUEST, "validation-failed", "Validation failed",
                "One or more fields are invalid.");
        pd.setProperty("errors", errors);
        return send(pd);
    }

    private static ProblemDetail problem(HttpStatus status, String type, String title, String detail) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, detail);
        pd.setType(URI.create(TYPE_BASE + type));
        pd.setTitle(title);
        return pd;
    }
}
