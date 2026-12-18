package com.moneytracker.notification;

/**
 * Each email type has a subject ({app} becomes the app name) and a Thymeleaf template at
 * templates/email/{template}.html, which fills in the shared templates/email/layout.html.
 */
public enum EmailType {

    VERIFY_EMAIL("Verify your email for {app}", "verify-email"),
    PASSWORD_RESET("Your {app} password reset code", "password-reset"),
    PASSWORD_CHANGED("Your {app} password was changed", "password-changed"),
    BUDGET_ALERT("Budget alert from {app}", "budget-alert"),
    LARGE_TRANSACTION("Large transaction recorded", "large-transaction"),
    RECURRING_REMINDER("Upcoming recurring payment", "recurring-reminder"),
    SUMMARY("Your {app} summary", "summary"),
    NEW_DEVICE_LOGIN("New sign-in to your {app} account", "new-device-login"),
    SUPPORT_TICKET("New support ticket", "support-ticket");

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
