package app.hopps.reimbursement.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IbanTest {

    @Test
    void acceptsValidIbansInAnySpacingAndCase() {
        assertTrue(Iban.isValid("DE89370400440532013000"));
        assertTrue(Iban.isValid("de89 3704 0044 0532 0130 00"));
        assertTrue(Iban.isValid("AT61 1904 3002 3457 3201"));
        assertTrue(Iban.isValid("CH93 0076 2011 6238 5295 7"));
    }

    @Test
    void rejectsTyposAndGarbage() {
        assertFalse(Iban.isValid("DE89370400440532013001"));
        assertFalse(Iban.isValid("DE98370400440532013000"));
        assertFalse(Iban.isValid("DE89"));
        assertFalse(Iban.isValid("not an iban"));
        assertFalse(Iban.isValid(""));
        assertFalse(Iban.isValid(null));
    }

    @Test
    void normalizesToUpperCaseWithoutSpaces() {
        assertEquals("DE89370400440532013000", Iban.normalize(" de89 3704 0044 0532 0130 00 "));
        assertNull(Iban.normalize(null));
    }
}
