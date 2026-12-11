package com.smartcare.util;

import com.smartcare.model.PasswordHash;

import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.Locale;

/**
 * Creates and checks password hashes (PBKDF2-HMAC-SHA256, 256-bit key, 16-byte random salt per
 * password). Plain-text passwords are never stored or logged.
 *
 * <p>New hashes use {@link #DEFAULT_ITERATIONS} (the OWASP Password Storage Cheat Sheet value
 * for PBKDF2-HMAC-SHA256). Hashes created with fewer iterations still verify and are upgraded
 * by {@code AuthenticationService} at the next successful sign-in.</p>
 */
public final class PasswordHasher {

    /** Iterations for new hashes. */
    public static final int DEFAULT_ITERATIONS = 600_000;
    /** Minimum accepted password length. */
    public static final int MIN_LENGTH = 8;
    /** Maximum accepted password length. */
    public static final int MAX_LENGTH = 128;

    private static final int KEY_BITS = 256;
    private static final int SALT_BYTES = 16;

    private final int iterations;
    private final SecureRandom random = new SecureRandom();

    public PasswordHasher() {
        this(DEFAULT_ITERATIONS);
    }

    /** Lower iteration counts are for fast unit tests only. */
    public PasswordHasher(int iterations) {
        if (iterations < 1_000) {
            throw new IllegalArgumentException("iterations too low: " + iterations);
        }
        this.iterations = iterations;
    }

    public int getIterations() {
        return iterations;
    }

    /** Hashes a password with a new random salt. */
    public PasswordHash hash(char[] password) {
        byte[] salt = new byte[SALT_BYTES];
        random.nextBytes(salt);
        try {
            byte[] key = SecurityUtils.pbkdf2(password, salt, iterations, KEY_BITS);
            try {
                return new PasswordHash(Base64.getEncoder().encodeToString(key),
                        Base64.getEncoder().encodeToString(salt), iterations, SecurityUtils.pbkdf2Algorithm());
            } finally {
                Arrays.fill(key, (byte) 0);
            }
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("PBKDF2 is not available in this JDK", ex);
        }
    }

    /** True when the password matches the stored hash (constant-time comparison). */
    public boolean verify(char[] password, PasswordHash stored) {
        if (password == null || stored == null || !SecurityUtils.pbkdf2Algorithm().equals(stored.algorithm())) {
            return false;
        }
        byte[] salt = Base64.getDecoder().decode(stored.salt());
        byte[] expected = Base64.getDecoder().decode(stored.hash());
        try {
            return SecurityUtils.pbkdf2Matches(password, salt, stored.iterations(), expected.length * 8, expected);
        } catch (GeneralSecurityException | IllegalArgumentException ex) {
            return false;
        } finally {
            Arrays.fill(salt, (byte) 0);
            Arrays.fill(expected, (byte) 0);
        }
    }

    /** Spends the same time as a real check (used when the username does not exist). */
    public void verifyDummy(char[] password) {
        try {
            byte[] key = SecurityUtils.pbkdf2(password == null ? new char[0] : password,
                    new byte[SALT_BYTES], iterations, KEY_BITS);
            Arrays.fill(key, (byte) 0);
        } catch (GeneralSecurityException ignored) {
            // nothing to do
        }
    }

    /** True when the stored hash should be recreated with the current settings. */
    public boolean needsRehash(PasswordHash stored) {
        return stored == null || stored.iterations() < iterations
                || !SecurityUtils.pbkdf2Algorithm().equals(stored.algorithm());
    }

    /**
     * Password rules: 8-128 characters, at least one letter and one digit, not the username.
     *
     * @return an explanation of the first rule that fails, or null when the password is acceptable
     */
    public static String policyViolation(String username, char[] password) {
        if (password == null || password.length < MIN_LENGTH) {
            return "Use at least " + MIN_LENGTH + " characters.";
        }
        if (password.length > MAX_LENGTH) {
            return "Use at most " + MAX_LENGTH + " characters.";
        }
        boolean letter = false;
        boolean digit = false;
        for (char c : password) {
            letter |= Character.isLetter(c);
            digit |= Character.isDigit(c);
        }
        if (!letter || !digit) {
            return "Use at least one letter and one number.";
        }
        if (username != null && !username.isBlank() && containsIgnoreCase(password, username.trim())) {
            return "The password must not contain the username.";
        }
        return null;
    }

    /** Substring check on the char array, so the password is never copied into a String. */
    private static boolean containsIgnoreCase(char[] text, String part) {
        String p = part.toLowerCase(Locale.ROOT);
        outer:
        for (int i = 0; i + p.length() <= text.length; i++) {
            for (int j = 0; j < p.length(); j++) {
                if (Character.toLowerCase(text[i + j]) != p.charAt(j)) {
                    continue outer;
                }
            }
            return true;
        }
        return false;
    }
}
