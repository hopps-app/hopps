package app.hopps.shared.domain;

import java.util.Locale;

/**
 * How hopps stores and compares email addresses: trimmed and lowercased, as the identity providers keep them. One place
 * for it, so an invitation, a registration and a member list all show the same address the same way, and an answer
 * never differs by whether an address was stored before.
 */
public final class EmailAddress {

    private EmailAddress() {
    }

    /**
     * The address trimmed and lowercased (independent of the default locale), or null if there is none.
     *
     * @param email
     *            the address as entered, possibly null or blank
     *
     * @return the normalized address, or null for null or a blank value
     */
    public static String normalize(String email) {
        if (email == null || email.isBlank()) {
            return null;
        }
        return email.strip().toLowerCase(Locale.ROOT);
    }
}
