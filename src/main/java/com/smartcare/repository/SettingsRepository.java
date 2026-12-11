package com.smartcare.repository;

import com.smartcare.exception.DataAccessException;

import java.util.Optional;

/** Key/value settings (table {@code system_settings}). */
public interface SettingsRepository {

    Optional<String> get(String key) throws DataAccessException;

    /** Integer setting, or {@code fallback} when missing, unreadable or not a number. */
    default int getInt(String key, int fallback) {
        try {
            return get(key).map(String::trim).map(Integer::parseInt).orElse(fallback);
        } catch (DataAccessException | NumberFormatException ex) {
            return fallback;
        }
    }
}
