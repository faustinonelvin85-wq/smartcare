package com.smartcare.config;

/** Application-wide constants (names, file locations, limits). */
public final class AppConfig {

    /** Application display name. */
    public static final String APP_NAME = "Smart Care V1.0";

    /**
     * Legacy Smart Care V1.0 data file, resolved against the working directory. MySQL is now the
     * data store; if this file exists at start-up it is imported once by
     * {@code com.smartcare.database.LegacyDataMigrator} and then left untouched.
     */
    public static final String DATA_FILE = "smartcare-data.bin";

    /** First patient number used when no data exists (IDs look like P-1001). */
    public static final int FIRST_PATIENT_NUMBER = 1001;
    /** First booking number used when no data exists (IDs look like SC-2001). */
    public static final int FIRST_BOOKING_NUMBER = 2001;
    /** First notification number (IDs look like NOTIF-1001). */
    public static final int FIRST_NOTIFICATION_NUMBER = 1001;
    /** Oldest notifications are dropped beyond this count. */
    public static final int MAX_NOTIFICATIONS = 200;

    private AppConfig() {
    }
}
