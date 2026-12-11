package com.smartcare.model;

/**
 * Stored password verifier (never the password itself).
 *
 * @param hash       Base64 PBKDF2 output
 * @param salt       Base64 random salt (unique per account)
 * @param iterations PBKDF2 iteration count used for this hash
 * @param algorithm  JCA algorithm name, e.g. PBKDF2WithHmacSHA256
 */
public record PasswordHash(String hash, String salt, int iterations, String algorithm) {

    @Override
    public String toString() {
        return "PasswordHash[" + algorithm + ", " + iterations + " iterations]";
    }
}
