package fpt.sportcentermanagement.common.util;

import java.util.Locale;

/**
 * Shared normalization helpers for account identifiers.
 */
public final class EmailUtils {

    private EmailUtils() {
    }

    public static String normalize(String email) {
        if (email == null) {
            return null;
        }
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
