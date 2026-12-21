package com.powerbank.feature.notification.presentation;

import com.powerbank.security.CurrentUser;
import com.powerbank.feature.notification.domain.NotificationService;
import com.powerbank.feature.notification.data.UserNotification;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {
    private final NotificationService notifications;
    public NotificationController(NotificationService notifications) { this.notifications = notifications; }
    /** The customer's notes, newest first; the response shape is this layer's job. */
    @GetMapping
    List<NotificationResponse> list(Authentication auth) {
        return notifications.list(CurrentUser.id(auth)).stream().map(NotificationController::toResponse).toList();
    }

    private static NotificationResponse toResponse(UserNotification n) {
        return new NotificationResponse(n.getId(), n.getTitle(), n.getMessage(), n.isRead(), n.getCreatedAt());
    }
    @GetMapping("/unread-count")
    Map<String, Long> unreadCount(Authentication auth) {
        return Map.of("count", notifications.unreadCount(CurrentUser.id(auth)));
    }
    @PostMapping("/{id}/read")
    ResponseEntity<Void> markRead(Authentication auth, @PathVariable Long id) {
        notifications.markRead(CurrentUser.id(auth), id); return ResponseEntity.noContent().build();
    }
    @PostMapping("/read-all")
    ResponseEntity<Void> markAllRead(Authentication auth) {
        notifications.markAllRead(CurrentUser.id(auth)); return ResponseEntity.noContent().build();
    }
}
