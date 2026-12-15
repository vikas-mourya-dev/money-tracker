package com.moneytracker.auth;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Links put in emails, under {@code app.links}. {@code {token}} is replaced with the token.
 *
 * @param verifyEmailUrl   opens in a browser and verifies at once
 * @param resetPasswordUrl usually an Android deep link that opens the reset screen
 */
@ConfigurationProperties(prefix = "app.links")
public record LinkProperties(String verifyEmailUrl, String resetPasswordUrl) {

    public LinkProperties {
        verifyEmailUrl = verifyEmailUrl == null
                ? "http://localhost:8080/api/v1/auth/verify-email?token={token}" : verifyEmailUrl;
        resetPasswordUrl = resetPasswordUrl == null
                ? "moneytracker://reset-password?token={token}" : resetPasswordUrl;
    }
}
