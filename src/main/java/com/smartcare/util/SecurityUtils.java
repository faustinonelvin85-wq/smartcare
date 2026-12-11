package com.smartcare.util;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Arrays;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/** Small, reusable security helpers (constant-time comparison and PBKDF2 hashing). */
public final class SecurityUtils {

    private static final String PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA256";

    private SecurityUtils() {
    }

    /** Compares two strings in constant time to avoid leaking information through timing. */
    public static boolean constantTimeEquals(String a, String b) {
        return MessageDigest.isEqual(
                a.getBytes(StandardCharsets.UTF_8),
                b.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Derives a PBKDF2-HMAC-SHA256 key. The caller must wipe the returned array after use;
     * this method clears its copy of the password spec.
     */
    public static byte[] pbkdf2(char[] password, byte[] salt, int iterations, int keyLengthBits)
            throws GeneralSecurityException {
        PBEKeySpec spec = new PBEKeySpec(password, salt, iterations, keyLengthBits);
        try {
            return SecretKeyFactory.getInstance(PBKDF2_ALGORITHM).generateSecret(spec).getEncoded();
        } finally {
            spec.clearPassword();
        }
    }

    /** JCA name of the PBKDF2 algorithm used by this application. */
    public static String pbkdf2Algorithm() {
        return PBKDF2_ALGORITHM;
    }

    /**
     * Derives a PBKDF2-HMAC-SHA256 hash of the password and compares it with the expected
     * hash in constant time. Intermediate key material is wiped afterwards; the caller
     * remains responsible for clearing {@code password}.
     *
     * @return true only when the derived hash equals {@code expectedHash}
     * @throws GeneralSecurityException if the PBKDF2 algorithm is unavailable
     */
    public static boolean pbkdf2Matches(char[] password, byte[] salt, int iterations, int keyLengthBits,
                                        byte[] expectedHash) throws GeneralSecurityException {
        byte[] actual = pbkdf2(password, salt, iterations, keyLengthBits);
        try {
            return MessageDigest.isEqual(actual, expectedHash);
        } finally {
            Arrays.fill(actual, (byte) 0);
        }
    }
}
