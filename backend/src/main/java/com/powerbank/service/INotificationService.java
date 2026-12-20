package com.powerbank.service;

/** Behaviour of {@link NotificationService}, so collaborators depend on the contract and not the class. */
public interface INotificationService {

    java.util.List<com.powerbank.dto.NotificationResponse> list(long p0);
    long unreadCount(long p0);
    void markRead(long p0, long p1);
    void markAllRead(long p0);
    void notifyInApp(long p0, java.lang.String p1, java.lang.String p2);
    void notifyUser(long p0, java.lang.String p1, java.lang.String p2);
}
