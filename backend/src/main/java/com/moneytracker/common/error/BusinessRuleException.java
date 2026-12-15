package com.moneytracker.common.error;

/** Thrown when a request is well formed but breaks a business rule, for example a transfer to the same account. */
public class BusinessRuleException extends RuntimeException {

    private final String code;

    public BusinessRuleException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
