package com.smartcare.repository.impl;

import com.smartcare.exception.DataAccessException;

import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.util.Locale;

/** Conversions between the application's value formats and SQL column types. */
final class JdbcSupport {

    /** Display format used by the app and {@code ClinicCatalog.TIME_SLOTS}, e.g. "09:00 AM". */
    private static final DateTimeFormatter TIME_OUT = DateTimeFormatter.ofPattern("hh:mm a", Locale.US);
    private static final DateTimeFormatter TIME_IN = new DateTimeFormatterBuilder()
            .parseCaseInsensitive().appendPattern("h:mm a").toFormatter(Locale.US);

    private JdbcSupport() {
    }

    /** "09:00 AM" → 09:00. Also accepts 24-hour "14:30". */
    static LocalTime parseSlot(String slot) throws DataAccessException {
        if (slot == null) {
            throw new DataAccessException("Appointment time is missing");
        }
        String s = slot.trim();
        try {
            return LocalTime.parse(s, TIME_IN);
        } catch (DateTimeParseException ex) {
            try {
                return LocalTime.parse(s);
            } catch (DateTimeParseException ex2) {
                throw new DataAccessException("Unrecognized appointment time: '" + slot + "'", ex);
            }
        }
    }

    /** 09:00 → "09:00 AM". */
    static String formatSlot(LocalTime time) {
        return time.format(TIME_OUT);
    }

    /**
     * Visit date string stored in {@code VisitNode} (written as {@code LocalDateTime.toString()})
     * → LocalDateTime. A plain date (yyyy-MM-dd) becomes midnight.
     */
    static LocalDateTime parseVisitDate(String value) throws DataAccessException {
        if (value == null || value.isBlank()) {
            throw new DataAccessException("Visit date is missing");
        }
        String s = value.trim();
        try {
            return LocalDateTime.parse(s);
        } catch (DateTimeParseException ex) {
            try {
                return LocalDate.parse(s).atStartOfDay();
            } catch (DateTimeParseException ex2) {
                throw new DataAccessException("Unrecognized visit date: '" + value + "'", ex);
            }
        }
    }

    static void setNullableString(PreparedStatement ps, int index, String value) throws SQLException {
        if (value == null || value.isBlank()) {
            ps.setNull(index, Types.VARCHAR);
        } else {
            ps.setString(index, value);
        }
    }

    static void setNullableInt(PreparedStatement ps, int index, Integer value) throws SQLException {
        if (value == null) {
            ps.setNull(index, Types.INTEGER);
        } else {
            ps.setInt(index, value);
        }
    }

    /** Escapes LIKE wildcards so user input is matched literally, and wraps it in %...%. */
    static String containsPattern(String text) {
        String escaped = text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return "%" + escaped + "%";
    }

    /** Numeric part of an ID such as "P-1001" or "SC-2001"; -1 when there is none. */
    static int numberOf(String id) {
        if (id == null) {
            return -1;
        }
        int dash = id.lastIndexOf('-');
        try {
            return Integer.parseInt(id.substring(dash + 1).trim());
        } catch (NumberFormatException ex) {
            return -1;
        }
    }
}
