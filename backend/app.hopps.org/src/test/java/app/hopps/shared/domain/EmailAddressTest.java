package app.hopps.shared.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class EmailAddressTest {

    @Test
    void trimsAndLowercasesRegardlessOfTheDefaultLocale() {
        assertEquals("kim.rakete@example.test", EmailAddress.normalize("  Kim.Rakete@EXAMPLE.test "));
        // The Turkish dotless i must not sneak in from the JVM's locale.
        assertEquals("ilka@example.test", EmailAddress.normalize("ILKA@example.test"));
    }

    @Test
    void hasNoAddressForNothingOrBlank() {
        assertNull(EmailAddress.normalize(null));
        assertNull(EmailAddress.normalize("   "));
    }
}
