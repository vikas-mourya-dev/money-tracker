package com.moneytracker.notification;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import com.moneytracker.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

/** Every email renders inside the shared layout. Previews land in target/email-previews to look at. */
class EmailTemplateTests extends IntegrationTest {

    @Autowired
    TemplateEngine templates;

    @Test
    void everyEmailHasTheHeaderAndFooter() throws Exception {
        Map<String, Object> vars = Map.ofEntries(
                Map.entry("appName", "Money Tracker"), Map.entry("year", 2026), Map.entry("name", "Vikas"),
                Map.entry("code", "482913"), Map.entry("minutes", 10), Map.entry("token", "abc123"),
                Map.entry("link", "moneytracker://verify?token=abc123"), Map.entry("percent", 92),
                Map.entry("spent", "9,200"), Map.entry("currency", "INR"), Map.entry("budgetName", "Food"),
                Map.entry("limit", "10,000"), Map.entry("period", "December"), Map.entry("amount", "25,000"),
                Map.entry("payee", "Croma"), Map.entry("account", "HDFC"), Map.entry("device", "ET45"),
                Map.entry("time", "18 Dec, 6:10 PM"), Map.entry("method", "password"), Map.entry("title", "Rent"),
                Map.entry("date", "1 Jan"), Map.entry("heading", "Your monthly summary"),
                Map.entry("periodLabel", "November"), Map.entry("from", "1 Nov"), Map.entry("to", "30 Nov"),
                Map.entry("income", "60,000"), Map.entry("expense", "41,250"), Map.entry("net", "18,750"),
                Map.entry("topCategories", List.of(Map.of("category", "Food", "total", "8,400", "share", 20))),
                Map.entry("overBudget", 1), Map.entry("kind", "BUG"), Map.entry("subject", "Wrong month"),
                Map.entry("fromName", "Vikas"), Map.entry("fromEmail", "user@example.com"),
                Map.entry("appVersion", "1.0.0"), Map.entry("message", "The chart shows the wrong month."),
                Map.entry("ticketId", "t-1"), Map.entry("hasLogs", true));
        Path out = Path.of("target", "email-previews");
        Files.createDirectories(out);
        for (EmailType type : EmailType.values()) {
            Context ctx = new Context();
            vars.forEach(ctx::setVariable);
            String html = templates.process("email/" + type.template(), ctx);
            assertThat(html).as(type.name()).contains("This is an automatic email from");
            assertThat(EmailOutboxSender.plainText(html)).as(type.name()).doesNotContain("<").contains("Money Tracker");
            assertThat(html).as(type.name()).contains("<h1");
            Files.writeString(out.resolve(type.template() + ".html"), html);
        }
    }
}
