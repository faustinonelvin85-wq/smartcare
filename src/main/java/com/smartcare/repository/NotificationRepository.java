package com.smartcare.repository;

import com.smartcare.exception.DataAccessException;
import com.smartcare.model.Notification;
import com.smartcare.model.Role;

import java.util.List;

/** Stored notifications (table {@code notifications}). IDs are the numeric part of "NOTIF-1001". */
public interface NotificationRepository {

    /** Stores a new unread notification and returns it with its ID. */
    Notification add(String type, String message, Role recipient, String appointmentId) throws DataAccessException;

    /** Newest non-archived notifications for the role, at most {@code limit}. */
    List<Notification> findInbox(Role recipient, int limit) throws DataAccessException;

    /** Number of unread, non-archived notifications for the role. */
    int countUnread(Role recipient) throws DataAccessException;

    /** Marks one notification read; false when it does not exist. */
    boolean markRead(long id) throws DataAccessException;

    /** Marks every non-archived notification of the role read; returns how many changed. */
    int markAllRead(Role recipient) throws DataAccessException;

    /** Archives (hides) every non-archived notification of the role; rows are kept. */
    int archiveAll(Role recipient) throws DataAccessException;

    /** Permanently deletes one notification; false when it does not exist. */
    boolean delete(long id) throws DataAccessException;
}
