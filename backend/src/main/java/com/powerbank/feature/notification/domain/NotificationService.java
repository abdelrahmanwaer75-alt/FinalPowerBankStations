package com.powerbank.feature.notification.domain;

import com.powerbank.feature.customer.data.UserAccount;
import com.powerbank.feature.notification.data.UserNotification;
import com.powerbank.exception.ApiException;
import com.powerbank.feature.customer.data.UserAccountRepository;
import com.powerbank.shared.email.EmailDeliveryService;
import com.powerbank.feature.customer.data.UserAccountRepository;
import com.powerbank.feature.notification.data.UserNotificationRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Service
@Transactional
public class NotificationService implements NotificationPort {
    private final UserNotificationRepository notifications;
    private final UserAccountRepository users;
    private final EmailDeliveryService email;
    public NotificationService(UserNotificationRepository notifications, UserAccountRepository users, EmailDeliveryService email) {
        this.notifications = notifications; this.users = users; this.email = email;
    }
    @Transactional(readOnly = true)
    public List<UserNotification> list(long userId) {
        return notifications.findTop100ByUserIdOrderByCreatedAtDesc(userId);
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
    @Override
    public void notifyInApp(long userId, String title, String message) {
        notifications.save(new UserNotification(userId, title, message));
    }

    @Override
    public void notifyUser(long userId, String title, String message) {
        UserAccount user = users.findById(userId).orElse(null);
        if (user == null) return;
        notifications.save(new UserNotification(userId, title, message));
        try { email.send(user.getEmail(), user.getFullName(), title, message); }
        catch (RuntimeException error) { System.err.printf("[EMAIL] Notification delivery failed for user id %d.%n", userId); }
    }
}
