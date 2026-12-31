package app.hopps.reimbursement.domain;

import java.math.BigInteger;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Checks and normalizes an IBAN: country code, check digits and account part, verified with the ISO 13616 mod-97 check.
 * The length of each country's IBAN is not checked; the mod-97 check catches typos and swapped digits anyway.
 */
public final class Iban {
    private static final Pattern FORMAT = Pattern.compile("[A-Z]{2}[0-9]{2}[A-Z0-9]{11,30}");
    private static final BigInteger NINETY_SEVEN = BigInteger.valueOf(97);

    private Iban() {
    }

    /** The IBAN without spaces, in upper case, as stored. Null stays null. */
    public static String normalize(String iban) {
        if (iban == null) {
            return null;
        }
        return iban.replaceAll("\\s+", "").toUpperCase(Locale.ROOT);
    }

    /** Whether the IBAN, in any spacing and case, is well-formed and passes the mod-97 check. */
    public static boolean isValid(String iban) {
        String normalized = normalize(iban);
        if (normalized == null || !FORMAT.matcher(normalized).matches()) {
            return false;
        }
        String rearranged = normalized.substring(4) + normalized.substring(0, 4);
        StringBuilder digits = new StringBuilder(rearranged.length() * 2);
        for (char c : rearranged.toCharArray()) {
            digits.append(Character.getNumericValue(c));
        }
        return new BigInteger(digits.toString()).mod(NINETY_SEVEN).intValue() == 1;
    }
}
