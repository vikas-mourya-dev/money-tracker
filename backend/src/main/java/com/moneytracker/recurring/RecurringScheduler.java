package com.moneytracker.recurring;

import java.time.Instant;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/** Runs due recurring rules and sends reminders. Off when {@code app.recurring.scheduler-enabled=false}. */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "app.recurring.scheduler-enabled", havingValue = "true", matchIfMissing = true)
class RecurringScheduler {

    private final RecurringService service;

    RecurringScheduler(RecurringService service) {
        this.service = service;
    }

    @Scheduled(fixedDelayString = "${app.recurring.poll-interval:PT60S}", initialDelayString = "PT10S")
    void run() {
        Instant now = Instant.now();
        service.runDue(now);
        service.sendReminders(now);
    }
}
