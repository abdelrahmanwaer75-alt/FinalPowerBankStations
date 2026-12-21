package com.powerbank.feature.notification.domain;

/**
 * What the rest of the system may ask of notifications: a note in the customer's
 * list, and a note that also goes out by email. Other features depend on this
 * interface, never on the implementation, so the delivery can change without
 * touching them.
 */
public interface NotificationPort {

    /** One note in the customer's in-app list. */
    void notifyInApp(long userId, String title, String message);

    /** The in-app note, plus an email when mail is configured. */
    void notifyUser(long userId, String title, String message);
}
