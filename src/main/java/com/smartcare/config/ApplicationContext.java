package com.smartcare.config;

import com.smartcare.database.DatabaseConnection;
import com.smartcare.repository.Repositories;
import com.smartcare.repository.impl.JdbcAuditLogRepository;
import com.smartcare.repository.impl.JdbcClinicRepository;
import com.smartcare.repository.impl.JdbcNotificationRepository;
import com.smartcare.repository.impl.JdbcSettingsRepository;
import com.smartcare.repository.impl.JdbcUserRepository;
import com.smartcare.service.AppointmentService;
import com.smartcare.service.AuditService;
import com.smartcare.service.AuthenticationService;
import com.smartcare.service.ClinicDataManager;
import com.smartcare.service.MetricsService;
import com.smartcare.service.NotificationService;
import com.smartcare.service.PatientService;
import com.smartcare.service.QueueService;
import com.smartcare.service.SessionManager;
import com.smartcare.service.UserService;
import com.smartcare.util.PasswordHasher;

import java.util.Objects;

/**
 * Composition root: creates the repositories and every service exactly once and wires them
 * together through their constructors. The UI receives this context and passes each panel only
 * the services it needs.
 */
public final class ApplicationContext {

    private final SessionManager sessionManager;
    private final AuthenticationService authenticationService;
    private final NotificationService notificationService;
    private final QueueService queueService;
    private final ClinicDataManager dataManager;
    private final PatientService patientService;
    private final AppointmentService appointmentService;
    private final MetricsService metricsService;
    private final UserService userService;
    private final AuditService auditService;
    private String storageDescription = "in-memory";

    /** Builds the services on the given repositories (tests pass in-memory ones). */
    public ApplicationContext(Repositories repositories) {
        this(repositories, new PasswordHasher());
    }

    public ApplicationContext(Repositories repositories, PasswordHasher hasher) {
        Objects.requireNonNull(repositories);
        Objects.requireNonNull(hasher);
        sessionManager = new SessionManager();
        authenticationService = new AuthenticationService(sessionManager, repositories.users(),
                repositories.settings(), repositories.auditLogs(), hasher);
        notificationService = new NotificationService(sessionManager, repositories.notifications());
        queueService = new QueueService();
        dataManager = new ClinicDataManager(repositories.clinic(), queueService, sessionManager);
        patientService = new PatientService(dataManager, queueService, sessionManager);
        appointmentService = new AppointmentService(dataManager, queueService, sessionManager);
        metricsService = new MetricsService(appointmentService, patientService, dataManager, sessionManager);
        userService = new UserService(sessionManager, repositories.users(), hasher);
        auditService = new AuditService(sessionManager, repositories.auditLogs());
    }

    /** MySQL repositories sharing one connection manager. */
    public static Repositories jdbcRepositories(DatabaseConnection db) {
        return new Repositories(
                new JdbcClinicRepository(db),
                new JdbcNotificationRepository(db),
                new JdbcUserRepository(db),
                new JdbcAuditLogRepository(db),
                new JdbcSettingsRepository(db));
    }

    /** Production context backed by MySQL. */
    public static ApplicationContext createDefault(DatabaseConnection db) {
        ApplicationContext ctx = new ApplicationContext(jdbcRepositories(db));
        ctx.storageDescription = db.getConfig().toString();
        return ctx;
    }

    /** Where the data is stored (e.g. "MySQL user@localhost:3306/smartcare_db ..."); never contains the password. */
    public String getStorageDescription() {
        return storageDescription;
    }

    /**
     * Loads the clinic records from the database. Call once at startup, before the UI is shown.
     *
     * @return false when the records could not be loaded (see {@code getDataManager().getLastPersistenceError()})
     */
    public boolean initialize() {
        return dataManager.load();
    }

    public SessionManager getSessionManager() { return sessionManager; }
    public AuthenticationService getAuthenticationService() { return authenticationService; }
    public NotificationService getNotificationService() { return notificationService; }
    public QueueService getQueueService() { return queueService; }
    public ClinicDataManager getDataManager() { return dataManager; }
    public PatientService getPatientService() { return patientService; }
    public AppointmentService getAppointmentService() { return appointmentService; }
    public MetricsService getMetricsService() { return metricsService; }
    public UserService getUserService() { return userService; }
    public AuditService getAuditService() { return auditService; }
}
