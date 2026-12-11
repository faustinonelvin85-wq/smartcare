package com.smartcare.service;

import com.smartcare.config.AppConfig;
import com.smartcare.exception.DataAccessException;
import com.smartcare.model.Notification;
import com.smartcare.model.Role;
import com.smartcare.repository.NotificationRepository;

import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Admin notification centre backed by MySQL (table {@code notifications}). Newest notifications
 * come first and at most {@link AppConfig#MAX_NOTIFICATIONS} are shown. Reading and managing
 * notifications requires an admin session.
 *
 * <p>Notifications caused by appointment changes are written by {@link ClinicDataManager} in the
 * same transaction as the change itself; {@link #add} is for stand-alone notifications.
 * "Clear all" archives the notifications (they stay in the database).</p>
 */
public class NotificationService {

    private final SessionManager session;
    private final NotificationRepository repository;
    private String lastError;

    public NotificationService(SessionManager session, NotificationRepository repository) {
        this.session = Objects.requireNonNull(session);
        this.repository = Objects.requireNonNull(repository);
    }

    /** Records a new admin notification (stand-alone; not part of a record change). */
    public synchronized boolean add(String type, String message) {
        try {
            repository.add(type, message, Role.ADMIN, null);
            lastError = null;
            return true;
        } catch (DataAccessException ex) {
            return failed(ex);
        }
    }

    /** Newest notifications (admin only; empty otherwise or when the database is unavailable). */
    public synchronized List<Notification> getNotifications() {
        if (!session.isAdmin()) {
            return Collections.emptyList();
        }
        try {
            List<Notification> list = repository.findInbox(Role.ADMIN, AppConfig.MAX_NOTIFICATIONS);
            lastError = null;
            return list;
        } catch (DataAccessException ex) {
            failed(ex);
            return Collections.emptyList();
        }
    }

    /** Number of unread notifications (admin only; 0 otherwise). */
    public synchronized int unreadCount() {
        if (!session.isAdmin()) {
            return 0;
        }
        try {
            return repository.countUnread(Role.ADMIN);
        } catch (DataAccessException ex) {
            failed(ex);
            return 0;
        }
    }

    /** Marks one notification as read; returns false if not found or not permitted. */
    public synchronized boolean markRead(String id) {
        long numeric = numericId(id);
        if (!session.isAdmin() || numeric < 0) {
            return false;
        }
        try {
            return repository.markRead(numeric);
        } catch (DataAccessException ex) {
            return failed(ex);
        }
    }

    /** Marks every notification as read (admin only). */
    public synchronized boolean markAllRead() {
        if (!session.isAdmin()) {
            return false;
        }
        try {
            repository.markAllRead(Role.ADMIN);
            return true;
        } catch (DataAccessException ex) {
            return failed(ex);
        }
    }

    /** Archives all notifications so the list is empty; they remain stored (admin only). */
    public synchronized boolean clear() {
        if (!session.isAdmin()) {
            return false;
        }
        try {
            repository.archiveAll(Role.ADMIN);
            return true;
        } catch (DataAccessException ex) {
            return failed(ex);
        }
    }

    /** Permanently deletes one notification (admin only). */
    public synchronized boolean delete(String id) {
        long numeric = numericId(id);
        if (!session.isAdmin() || numeric < 0) {
            return false;
        }
        try {
            return repository.delete(numeric);
        } catch (DataAccessException ex) {
            return failed(ex);
        }
    }

    /** Most recent database error, or null. */
    public synchronized String getLastError() {
        return lastError;
    }

    private boolean failed(DataAccessException ex) {
        lastError = "Notifications unavailable: " + ex.getMessage();
        System.err.println(lastError);
        return false;
    }

    /** "NOTIF-1001" → 1001; -1 for any other format. */
    static long numericId(String id) {
        if (id == null || !id.startsWith("NOTIF-")) {
            return -1;
        }
        try {
            return Long.parseLong(id.substring("NOTIF-".length()));
        } catch (NumberFormatException ex) {
            return -1;
        }
    }
}
