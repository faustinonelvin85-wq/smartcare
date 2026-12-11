package com.smartcare.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smartcare.InMemoryRepositories;
import com.smartcare.config.ApplicationContext;
import com.smartcare.model.Role;
import com.smartcare.model.UserAccount;
import com.smartcare.service.AuthenticationService.LoginStatus;
import com.smartcare.util.PasswordHasher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AuthenticationServiceTest {

    private InMemoryRepositories store;
    private ApplicationContext context;
    private SessionManager session;
    private AuthenticationService auth;

    @BeforeEach
    void setUp() {
        store = new InMemoryRepositories();
        context = new ApplicationContext(store.repositories(), new PasswordHasher(1_000));
        session = context.getSessionManager();
        auth = context.getAuthenticationService();
    }

    private UserAccount account(String username) throws Exception {
        return store.repositories().users().findByUsername(username).orElseThrow();
    }

    @Test
    void initialAccountsSignInWithTheirRoleButMustChangePassword() {
        assertEquals(LoginStatus.PASSWORD_CHANGE_REQUIRED, auth.authenticate(true, "admin", "admin123".toCharArray()).status());
        assertEquals(Role.ADMIN, session.getRole());
        assertFalse(session.isAdmin(), "staff operations stay blocked until the password is changed");
        assertTrue(auth.login(false, " Patient ", "patient123".toCharArray()));
        assertEquals(Role.PATIENT, session.getRole());
    }

    @Test
    void wrongPasswordOrWrongAccountTypeIsRejected() {
        assertFalse(auth.login(true, "admin", "wrong".toCharArray()));
        assertFalse(auth.login(true, "patient", "patient123".toCharArray()));
        assertFalse(auth.login(false, "admin", "admin123".toCharArray()));
        assertFalse(auth.login(true, "nobody", "admin123".toCharArray()));
        assertEquals(Role.GUEST, session.getRole());
    }

    @Test
    void passwordChangeIsEnforcedHashedAndAudited() throws Exception {
        auth.authenticate(true, "admin", "admin123".toCharArray());
        assertEquals("Use at least 8 characters.", auth.changePassword("admin123".toCharArray(), "short1".toCharArray()));
        assertEquals("Use at least one letter and one number.",
                auth.changePassword("admin123".toCharArray(), "onlyletters".toCharArray()));
        assertEquals("The current password is not correct.",
                auth.changePassword("bad".toCharArray(), "NewPass2026".toCharArray()));
        assertNull(auth.changePassword("admin123".toCharArray(), "NewPass2026".toCharArray()));
        assertTrue(session.isAdmin());

        UserAccount stored = account("admin");
        assertFalse(stored.mustChangePassword());
        assertEquals(1_000, stored.passwordHash().iterations());
        assertNotEquals("U21hcnRDYXJlRGVtb0FkbWluU2FsdA==", stored.passwordHash().salt(), "a new random salt is used");
        assertFalse(stored.passwordHash().hash().contains("NewPass2026"));

        auth.logout();
        assertFalse(auth.login(true, "admin", "admin123".toCharArray()), "old password no longer works");
        assertEquals(LoginStatus.SUCCESS, auth.authenticate(true, "admin", "NewPass2026".toCharArray()).status());
        assertTrue(store.auditEntries().stream().anyMatch(e -> "PASSWORD_CHANGE".equals(e.action())));
    }

    @Test
    void accountLocksAfterFiveWrongPasswords() throws Exception {
        for (int i = 0; i < 4; i++) {
            assertEquals(LoginStatus.INVALID_CREDENTIALS, auth.authenticate(true, "admin", "nope".toCharArray()).status());
        }
        assertEquals(LoginStatus.LOCKED, auth.authenticate(true, "admin", "nope".toCharArray()).status());
        assertEquals(LoginStatus.LOCKED, auth.authenticate(true, "admin", "admin123".toCharArray()).status(),
                "even the right password is refused while locked");
        assertTrue(account("admin").isLocked(java.time.LocalDateTime.now()));
        assertTrue(store.auditEntries().stream().anyMatch(e -> "ACCOUNT_LOCKED".equals(e.action())));
    }

    @Test
    void oldHashIsUpgradedAfterSuccessfulSignIn() throws Exception {
        // the seed hash uses 120,000 iterations; a hasher configured for more upgrades it
        ApplicationContext stronger = new ApplicationContext(store.repositories(), new PasswordHasher(150_000));
        assertEquals(120_000, account("patient").passwordHash().iterations());
        assertTrue(stronger.getAuthenticationService().login(false, "patient", "patient123".toCharArray()));
        assertEquals(150_000, account("patient").passwordHash().iterations());
        assertTrue(account("patient").mustChangePassword(), "upgrade keeps the must-change flag");
        assertTrue(stronger.getAuthenticationService().login(false, "patient", "patient123".toCharArray()),
                "the upgraded hash still verifies");
    }

    @Test
    void logoutReturnsToGuest() {
        auth.login(true, "admin", "admin123".toCharArray());
        auth.logout();
        assertEquals(Role.GUEST, session.getRole());
        assertNull(session.getUserId());
    }
}
