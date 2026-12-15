package com.moneytracker.notification;

/** Each email type has a subject and a Thymeleaf template at templates/email/{template}.html. */
public enum EmailType {

    VERIFY_EMAIL("Verify your email for Money Tracker", "verify-email"),
    PASSWORD_RESET("Reset your Money Tracker password", "password-reset"),
    PASSWORD_CHANGED("Your Money Tracker password was changed", "password-changed"),
    BUDGET_ALERT("Budget alert from Money Tracker", "budget-alert"),
    LARGE_TRANSACTION("Large transaction recorded", "large-transaction"),
    RECURRING_REMINDER("Upcoming recurring payment", "recurring-reminder"),
    SUMMARY("Your Money Tracker summary", "summary"),
    NEW_DEVICE_LOGIN("New sign-in to your Money Tracker account", "new-device-login"),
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
