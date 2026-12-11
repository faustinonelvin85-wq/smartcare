package com.smartcare.model;

import java.time.LocalDateTime;

/**
 * Admin notification (new booking, status change, etc.).
 * Details are immutable; only the read flag can change.
 * Stored in the MySQL table {@code notifications}; the ID shown here is
 * {@code "NOTIF-" + notification_id}.
 */
public class Notification {

    private final String id;
    private final String type;
    private final String message;
    private final LocalDateTime timestamp;
    private boolean read;

    public Notification(String id, String type, String message, LocalDateTime timestamp, boolean read) {
        this.id = id;
        this.type = type;
        this.message = message;
        this.timestamp = timestamp;
        this.read = read;
    }

    public String getId() { return id; }
    public String getType() { return type; }
    public String getMessage() { return message; }
    public LocalDateTime getTimestamp() { return timestamp; }
    public boolean isRead() { return read; }

    public void markRead() { this.read = true; }

    /** Returns a defensive copy so callers cannot change the stored notification. */
    public Notification copy() {
        return new Notification(id, type, message, timestamp, read);
    }
}
