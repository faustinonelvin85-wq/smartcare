package com.smartcare.repository;

import java.util.Objects;

/** The set of repositories the application needs (MySQL in production, in-memory fakes in tests). */
public record Repositories(
        DataRepository clinic,
        NotificationRepository notifications,
        UserRepository users,
        AuditLogRepository auditLogs,
        SettingsRepository settings) {

    public Repositories {
        Objects.requireNonNull(clinic, "clinic");
        Objects.requireNonNull(notifications, "notifications");
        Objects.requireNonNull(users, "users");
        Objects.requireNonNull(auditLogs, "auditLogs");
        Objects.requireNonNull(settings, "settings");
    }
}
