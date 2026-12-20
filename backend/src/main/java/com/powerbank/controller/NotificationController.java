package com.powerbank.controller;
import com.powerbank.service.INotificationService;

import com.powerbank.dto.NotificationResponse;
import com.powerbank.security.CurrentUser;
import com.powerbank.service.NotificationService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {
    private final INotificationService notifications;
    public NotificationController(INotificationService notifications) { this.notifications = notifications; }
    @GetMapping
    List<NotificationResponse> list(Authentication auth) { return notifications.list(CurrentUser.id(auth)); }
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
