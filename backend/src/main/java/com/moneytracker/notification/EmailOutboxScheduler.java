package com.moneytracker.notification;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/** Polls the outbox every few seconds. Off when {@code app.mail.sender-enabled=false}. */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "app.mail.sender-enabled", havingValue = "true", matchIfMissing = true)
class EmailOutboxScheduler {

    private final EmailOutboxSender sender;

    EmailOutboxScheduler(EmailOutboxSender sender) {
        this.sender = sender;
    }

    @Scheduled(fixedDelayString = "${app.mail.poll-interval:PT5S}")
    void poll() {
        while (sender.sendPending() > 0) {
            // keep draining while there is work
        }
    }
}
