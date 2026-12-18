package com.moneytracker.notification;

import java.time.Instant;
import java.util.UUID;

import com.moneytracker.common.error.NotFoundException;
import com.moneytracker.common.security.CurrentUser;
import com.moneytracker.common.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/** The in-app notification list (budget alerts, reminders and so on). */
@RestController
@RequestMapping("/api/v1/notifications")
@Tag(name = "Notifications")
@SecurityRequirement(name = "bearer")
@Validated
class NotificationController {

    private final NotificationRepository repository;
    private final ObjectMapper json;

    NotificationController(NotificationRepository repository, ObjectMapper json) {
        this.repository = repository;
        this.json = json;
    }

    record NotificationView(UUID id, String type, JsonNode data, Instant createdAt, Instant readAt) {
    }

    record UnreadCount(long unread) {
    }

    @GetMapping
    @Transactional(readOnly = true)
    @Operation(summary = "Your in-app notifications, newest first")
    public PageResponse<NotificationView> list(@RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "30") @Min(1) @Max(100) int size) {
        return PageResponse.of(repository
                .findByUserIdAndChannelOrderByCreatedAtDesc(CurrentUser.id(), Notification.IN_APP,
                        PageRequest.of(page, size))
                .map(n -> new NotificationView(n.getId(), n.getType(), com.moneytracker.common.JsonText.tree(json, n.getPayload()),
                        n.getCreatedAt(), n.getReadAt())));
    }

    @GetMapping("/unread-count")
    UnreadCount unread() {
        return new UnreadCount(repository.countByUserIdAndChannelAndReadAtIsNull(CurrentUser.id(), Notification.IN_APP));
    }

    @PostMapping("/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void read(@PathVariable UUID id) {
        repository.findByIdAndUserId(id, CurrentUser.id())
                .orElseThrow(() -> new NotFoundException("Notification", id))
                .markRead(Instant.now());
    }

    @PostMapping("/read-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void readAll() {
        repository.markAllRead(CurrentUser.id(), Instant.now());
    }
}
