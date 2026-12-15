package com.moneytracker.notification;

/** Each email type has a subject and a Thymeleaf template at templates/email/{template}.html. */
public enum EmailType {

    VERIFY_EMAIL("Verify your email for Money Tracker", "verify-email"),
    PASSWORD_RESET("Reset your Money Tracker password", "password-reset"),
    PASSWORD_CHANGED("Your Money Tracker password was changed", "password-changed");

    private final String subject;
    private final String template;

    EmailType(String subject, String template) {
        this.subject = subject;
        this.template = template;
    }

    public String subject() {
        return subject;
    }

    public String template() {
        return template;
    }
}
