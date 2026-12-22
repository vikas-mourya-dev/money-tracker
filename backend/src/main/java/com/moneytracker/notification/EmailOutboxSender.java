package com.moneytracker.notification;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

/** Sends pending emails from the notifications outbox, with retries. */
@Component
@EnableConfigurationProperties(MailProperties.class)
public class EmailOutboxSender {

    private static final Logger log = LoggerFactory.getLogger(EmailOutboxSender.class);
    private static final int BATCH = 20;

    private final NotificationRepository repository;
    private final JavaMailSender mailSender;
    private final TemplateEngine templates;
    private final ObjectMapper json;
    private final MailProperties props;

    public EmailOutboxSender(NotificationRepository repository, JavaMailSender mailSender, TemplateEngine templates,
            ObjectMapper json, MailProperties props) {
        this.repository = repository;
        this.mailSender = mailSender;
        this.templates = templates;
        this.json = json;
        this.props = props;
    }

    /** Sends one batch; returns how many were sent. */
    @Transactional
    public int sendPending() {
        List<Notification> batch = repository.lockPendingEmails(BATCH);
        int sent = 0;
        for (Notification n : batch) {
            try {
                Map<String, Object> payload = json.readValue(n.getPayload(), new TypeReference<>() {});
                send(n, payload);
                log.info("Email {} ({}) sent", n.getId(), n.getType());
                n.markSent(json.writeValueAsString(redact(payload)), Instant.now());
                sent++;
            } catch (Exception e) {
                log.warn("Email {} ({}) failed: {}", n.getId(), n.getType(), e.getMessage());
                n.markAttemptFailed(e.getMessage(), props.maxAttempts());
            }
        }
        return sent;
    }

    @SuppressWarnings("unchecked")
    private void send(Notification n, Map<String, Object> payload) throws Exception {
        EmailType type = EmailType.valueOf(n.getType());
        Map<String, Object> vars = (Map<String, Object>) payload.getOrDefault("vars", Map.of());
        Context ctx = new Context();
        ctx.setVariable("appName", props.appName());
        ctx.setVariable("year", java.time.Year.now().getValue());
        vars.forEach((k, v) -> ctx.setVariable(k.startsWith(NotificationService.SECRET_PREFIX)
                ? k.substring(NotificationService.SECRET_PREFIX.length()) : k, v));
        String html = templates.process("email/" + type.template(), ctx);

        MimeMessage message = mailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
        helper.setFrom(props.from());
        helper.setTo((String) payload.get("to"));
        Object subject = vars.get("subject");
        helper.setSubject(subject instanceof String s && !s.isBlank() ? s : type.subject().replace("{app}", props.appName()));
        helper.setText(plainText(html), html); // plain text for mail apps that don't show HTML
        mailSender.send(message);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> redact(Map<String, Object> payload) {
        Map<String, Object> copy = new LinkedHashMap<>(payload);
        Map<String, Object> vars = new LinkedHashMap<>((Map<String, Object>) payload.getOrDefault("vars", Map.of()));
        vars.replaceAll((k, v) -> k.startsWith(NotificationService.SECRET_PREFIX) ? "[sent]" : v);
        copy.put("vars", vars);
        return copy;
    }

    /** A readable plain-text copy of the HTML: no tags, links kept as text, blank lines between blocks. */
    static String plainText(String html) {
        String text = html.replaceAll("(?is)<(head|style|script)[^>]*>.*?</\\1>", "")
                .replaceAll("(?is)<a [^>]*href=\"([^\"]+)\"[^>]*>(.*?)</a>", "$2 ($1)")
                .replaceAll("(?i)<br\\s*/?>", "\n")
                .replaceAll("(?i)</(p|h1|h2|h3|div|tr|table)>", "\n\n")
                .replaceAll("(?i)</td>", "  ")
                .replaceAll("<[^>]+>", "")
                .replace("&#8377;", "₹").replace("&copy;", "(c)").replace("&nbsp;", " ")
                .replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&#39;", "'").replace("&quot;", "\"");
        return text.lines().map(String::strip).collect(java.util.stream.Collectors.joining("\n"))
                .replaceAll("\n{3,}", "\n\n").strip();
    }
}
