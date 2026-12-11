package com.smartcare.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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

class UserServiceTest {

    private ApplicationContext context;
    private UserService users;
    private AuthenticationService auth;

    @BeforeEach
    void signInAsAdmin() {
        context = new ApplicationContext(new InMemoryRepositories().repositories(), new PasswordHasher(1_000));
        users = context.getUserService();
        auth = context.getAuthenticationService();
        auth.authenticate(true, "admin", "admin123".toCharArray());
        assertNull(auth.changePassword("admin123".toCharArray(), "Clinic2026x".toCharArray()));
    }

    private UserAccount find(String username) {
        return users.listUsers().stream().filter(u -> u.username().equals(username)).findFirst().orElseThrow();
    }

    @Test
    void createdAccountMustChangeTemporaryPassword() {
        assertTrue(users.createUser("nurse.ana", "Ana Reyes", Role.ADMIN, "Temp2026a".toCharArray()).success());
        assertFalse(users.createUser("nurse.ana", "Other", Role.ADMIN, "Temp2026a".toCharArray()).success(), "duplicate");
        assertFalse(users.createUser("x", "Bad", Role.ADMIN, "Temp2026a".toCharArray()).success(), "username too short");
        assertFalse(users.createUser("weak.pw", "Weak", Role.PATIENT, "short".toCharArray()).success());
        assertNull(find("nurse.ana").passwordHash(), "UI copies carry no password data");

        auth.logout();
        assertEquals(LoginStatus.PASSWORD_CHANGE_REQUIRED,
                auth.authenticate(true, "nurse.ana", "Temp2026a".toCharArray()).status());
    }

    @Test
    void lastAdminAndOwnAccountAreProtected() {
        UserAccount admin = find("admin");
        assertFalse(users.updateUser(admin.id(), admin.fullName(), Role.PATIENT, true).success());
        assertFalse(users.updateUser(admin.id(), admin.fullName(), Role.ADMIN, false).success());
        assertTrue(users.updateUser(admin.id(), "Head Nurse", Role.ADMIN, true).success());
        assertEquals("Head Nurse", find("admin").fullName());
    }

    @Test
    void resetPasswordAndUnlock() {
        UserAccount patient = find("patient");
        assertTrue(users.resetPassword(patient.id(), "Kiosk2026z".toCharArray()).success());
        auth.logout();
        assertEquals(LoginStatus.PASSWORD_CHANGE_REQUIRED,
                auth.authenticate(false, "patient", "Kiosk2026z".toCharArray()).status());
    }

    @Test
    void nonAdminCannotManageUsers() {
        auth.logout();
        assertTrue(users.listUsers().isEmpty());
        assertFalse(users.createUser("someone", "Someone", Role.ADMIN, "Temp2026a".toCharArray()).success());
    }
}
