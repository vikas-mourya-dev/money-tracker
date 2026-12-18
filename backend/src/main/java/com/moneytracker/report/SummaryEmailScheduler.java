package com.moneytracker.report;

import java.time.Instant;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/** Checks for due summary emails. Off when {@code app.summary.scheduler-enabled=false}. */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "app.summary.scheduler-enabled", havingValue = "true", matchIfMissing = true)
class SummaryEmailScheduler {

    private final SummaryEmailService service;

    SummaryEmailScheduler(SummaryEmailService service) {
        this.service = service;
    }

    @Scheduled(fixedDelayString = "${app.summary.poll-interval:PT15M}", initialDelayString = "PT30S")
    void run() {
        service.sendDue(Instant.now());
    }
}
