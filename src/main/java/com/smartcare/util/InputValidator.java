package com.smartcare.util;

import java.util.regex.Pattern;

/**
 * Input format rules shared by the booking form (immediate feedback) and the service
 * layer (authoritative validation), so both always apply the same patterns.
 */
public final class InputValidator {

    /** 2-80 characters: a letter first, then letters, spaces, periods, apostrophes or hyphens. */
    private static final Pattern PATIENT_NAME = Pattern.compile("[\\p{L}][\\p{L} .'-]{1,79}");
    /** Philippine mobile number: 09XXXXXXXXX or +639XXXXXXXXX. */
    private static final Pattern PH_MOBILE = Pattern.compile("(?:\\+63|0)9\\d{9}");
    private static final Pattern EMAIL = Pattern.compile("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");

    /** Lowest accepted patient age. */
    public static final int MIN_AGE = 0;
    /** Highest accepted patient age. */
    public static final int MAX_AGE = 120;

    private InputValidator() {
    }

    /** True when the value is null, empty or only whitespace. */
    public static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    public static boolean isValidPatientName(String name) {
        return name != null && PATIENT_NAME.matcher(name.trim()).matches();
    }

    public static boolean isValidPhone(String phone) {
        return phone != null && PH_MOBILE.matcher(phone.trim()).matches();
    }

    /** Email is optional: blank is valid, otherwise it must look like an address. */
    public static boolean isValidOptionalEmail(String email) {
        return isBlank(email) || EMAIL.matcher(email).matches();
    }

    public static boolean isValidAge(int age) {
        return age >= MIN_AGE && age <= MAX_AGE;
    }

    /**
     * Normalizes a phone number for comparison: strips spaces, parentheses and hyphens,
     * and converts the +63 prefix to a leading 0.
     */
    public static String normalizePhone(String phone) {
        if (phone == null) {
            return "";
        }
        String value = phone.replaceAll("[\\s()-]", "");
        return value.startsWith("+63") ? "0" + value.substring(3) : value;
    }
}
