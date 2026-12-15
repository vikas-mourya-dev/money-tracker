package com.moneytracker.report;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.moneytracker.notification.EmailType;
import com.moneytracker.notification.NotificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Weekly (each Monday) and monthly (each 1st) summary emails, sent from 08:00 in the user's own timezone. Each
 * period is sent once, whatever time the job runs.
 */
@Service
public class SummaryEmailService {

    static final int SEND_HOUR = 8;
    private static final Logger log = LoggerFactory.getLogger(SummaryEmailService.class);

    private final JdbcTemplate jdbc;
    private final ReportService reports;
    private final NotificationService notifications;

    SummaryEmailService(JdbcTemplate jdbc, ReportService reports, NotificationService notifications) {
        this.jdbc = jdbc;
        this.reports = reports;
        this.notifications = notifications;
    }

    record Candidate(UUID userId, String email, String name, ZoneId zone, String frequency) {
    }

    /** The period a summary covers, or null when none is due at this time. */
    record Period(LocalDate from, LocalDate to, String label, String heading) {
    }

    /** No outer transaction: each email is queued on its own, so one failure does not undo the rest. */
    public int sendDue(Instant now) {
        List<Candidate> candidates = jdbc.query("""
                SELECT u.id, u.email, u.full_name, u.timezone, COALESCE(p.summary_email_frequency, 'MONTHLY')
                FROM users u LEFT JOIN user_preferences p ON p.user_id = u.id
                WHERE u.deleted_at IS NULL AND u.status = 'ACTIVE' AND u.email_verified
                  AND COALESCE(p.summary_email_frequency, 'MONTHLY') <> 'NONE'
                """, (rs, i) -> new Candidate(rs.getObject(1, UUID.class), rs.getString(2), rs.getString(3),
                ZoneId.of(rs.getString(4)), rs.getString(5)));
        int sent = 0;
        for (Candidate c : candidates) {
            Period period = due(c.frequency(), now.atZone(c.zone()));
            if (period == null) {
                continue;
            }
            String key = c.frequency() + ":" + period.from();
            if (notifications.alreadySent(c.userId(), EmailType.SUMMARY.name(), key)) {
                continue;
            }
            try {
                notifications.queueEmail(c.userId(), c.email(), EmailType.SUMMARY, variables(c, period), key);
                sent++;
            } catch (RuntimeException e) {
                log.warn("Summary email for user {} failed: {}", c.userId(), e.getMessage());
            }
        }
        return sent;
    }

    static Period due(String frequency, ZonedDateTime local) {
        if (local.getHour() < SEND_HOUR) {
            return null;
        }
        LocalDate today = local.toLocalDate();
        if ("WEEKLY".equals(frequency) && today.getDayOfWeek() == DayOfWeek.MONDAY) {
            LocalDate from = today.minusWeeks(1);
            return new Period(from, today.minusDays(1), "last week", "Your weekly summary");
        }
        if ("MONTHLY".equals(frequency) && today.getDayOfMonth() == 1) {
            LocalDate from = today.minusMonths(1);
            return new Period(from, from.with(TemporalAdjusters.lastDayOfMonth()),
                    from.getMonth().getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH) + " "
                            + from.getYear(), "Your monthly summary");
        }
        return null;
    }

    Map<String, Object> variables(Candidate c, Period p) {
        Report totals = reports.run(c.userId(), ReportType.INCOME_VS_EXPENSE,
                new ReportService.Query(p.from(), p.to(), GroupBy.YEAR, null, false, 0));
        Report categories = reports.run(c.userId(), ReportType.SPENDING_BY_CATEGORY,
                new ReportService.Query(p.from(), p.to(), null, null, true, 0));
        Report budgets = reports.run(c.userId(), ReportType.BUDGET_PERFORMANCE,
                new ReportService.Query(p.from(), p.to(), null, null, false, 0));
        Map<String, Object> vars = new LinkedHashMap<>();
        vars.put("subject", p.heading() + " for " + p.label());
        vars.put("heading", p.heading());
        vars.put("name", c.name());
        vars.put("periodLabel", p.label());
        vars.put("from", p.from().toString());
        vars.put("to", p.to().toString());
        vars.put("currency", totals.currency());
        vars.put("income", money(totals.totals().get("income")));
        vars.put("expense", money(totals.totals().get("expense")));
        vars.put("net", money(totals.totals().get("net")));
        vars.put("topCategories", categories.rows().stream().limit(5).map(r -> Map.of(
                "category", r.get("category"),
                "total", money(r.get("total")),
                "share", r.get("share").toString())).toList());
        vars.put("overBudget", budgets.rows().stream().filter(r -> Boolean.TRUE.equals(r.get("exceeded"))).count());
        return vars;
    }

    private static String money(Object v) {
        BigDecimal b = v instanceof BigDecimal d ? d : BigDecimal.ZERO;
        return b.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString();
    }
}
