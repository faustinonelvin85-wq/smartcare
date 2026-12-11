package com.smartcare.repository;

import com.smartcare.exception.DataAccessException;
import com.smartcare.model.DashboardStats;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Persistence contract for the clinic records (patients, appointments, visit history,
 * ID counters). The service layer depends only on this interface; the MySQL implementation
 * is {@code com.smartcare.repository.impl.JdbcClinicRepository}.
 *
 * <p>Changes are written as a {@link ChangeSet}: only the rows that changed, together with the
 * audit-log and notification rows of the same action, in one transaction. Nothing is deleted
 * and re-inserted during normal saves.</p>
 */
public interface DataRepository {

    /**
     * Loads all clinic records.
     *
     * @return the stored data (an empty snapshot when nothing is stored yet), or an empty
     *         Optional when the store does not exist
     * @throws DataAccessException if the data cannot be read
     */
    Optional<DataSnapshot> load() throws DataAccessException;

    /**
     * Applies the changes atomically: either every row is written or none is.
     *
     * @throws DataAccessException if the changes could not be stored (nothing was changed)
     */
    void apply(ChangeSet changes) throws DataAccessException;

    /** Dashboard statistics computed by the store (SQL COUNTs for MySQL). */
    DashboardStats dashboardStats(LocalDate today) throws DataAccessException;

    /** IDs of patients whose ID, name or phone contains {@code query}, best matches first. */
    List<String> searchPatientIds(String query, int limit) throws DataAccessException;
}
