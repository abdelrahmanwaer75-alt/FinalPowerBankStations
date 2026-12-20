package com.powerbank.service;

import com.powerbank.dto.NotificationResponse;
import com.powerbank.entity.UserAccount;
import com.powerbank.entity.UserNotification;
import com.powerbank.exception.ApiException;
import com.powerbank.repository.UserAccountRepository;
import com.powerbank.repository.UserNotificationRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Service
@Transactional
public class NotificationService implements INotificationService {
    private final UserNotificationRepository notifications;
    private final UserAccountRepository users;
    private final IEmailDeliveryService email;
    public NotificationService(UserNotificationRepository notifications, UserAccountRepository users, IEmailDeliveryService email) {
        this.notifications = notifications; this.users = users; this.email = email;
    }
    @Transactional(readOnly = true)
    public List<NotificationResponse> list(long userId) {
        return notifications.findTop100ByUserIdOrderByCreatedAtDesc(userId).stream().map(this::toResponse).toList();
    }
    @Transactional(readOnly = true)
    public long unreadCount(long userId) { return notifications.countByUserIdAndReadFalse(userId); }
    public void markRead(long userId, long notificationId) {
        UserNotification notification = notifications.findByIdAndUserId(notificationId, userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOTIFICATION_NOT_FOUND", "Notification not found"));
        notification.markRead();
    }
    public void markAllRead(long userId) {
        notifications.markAllRead(userId);
    }
    /** In-app only: no email. Used for the running-rental notices he asked for. */
    public void notifyInApp(long userId, String title, String message) {
        notifications.save(new UserNotification(userId, title, message));
    }

    public void notifyUser(long userId, String title, String message) {
        UserAccount user = users.findById(userId).orElse(null);
        if (user == null) return;
        notifications.save(new UserNotification(userId, title, message));
        try { email.send(user.getEmail(), user.getFullName(), title, message); }
        catch (RuntimeException error) { System.err.printf("[EMAIL] Notification delivery failed for user id %d.%n", userId); }
    }
    private NotificationResponse toResponse(UserNotification n) {
        return new NotificationResponse(n.getId(), n.getTitle(), n.getMessage(), n.isRead(), n.getCreatedAt());
    }
}
