package app.hopps.shared.tenancy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TenancyStartupValidatorTest {

    @Test
    @DisplayName("single-tenant mode accepts an empty database and exactly one organization")
    void singleAcceptsZeroOrOne() {
        assertDoesNotThrow(() -> TenancyStartupValidator.validate(TenancyConfig.Mode.SINGLE, 0));
        assertDoesNotThrow(() -> TenancyStartupValidator.validate(TenancyConfig.Mode.SINGLE, 1));
    }

    @Test
    @DisplayName("single-tenant mode refuses to start on a database with several organizations")
    void singleRefusesSeveral() {
        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> TenancyStartupValidator.validate(TenancyConfig.Mode.SINGLE, 2));
        assertTrue(e.getMessage().contains("HOPPS_TENANCY_MODE=single"));
        assertTrue(e.getMessage().contains("2 active organizations"));
    }

    @Test
    @DisplayName("multi-tenant mode never complains")
    void multiAcceptsAnything() {
        assertDoesNotThrow(() -> TenancyStartupValidator.validate(TenancyConfig.Mode.MULTI, 0));
        assertDoesNotThrow(() -> TenancyStartupValidator.validate(TenancyConfig.Mode.MULTI, 25));
    }

    @Test
    @DisplayName("accepts a setup owner email in single-tenant mode, and none in either mode")
    void setupOwnerAccepted() {
        assertDoesNotThrow(() -> TenancyStartupValidator.validateSetupOwner(TenancyConfig.Mode.SINGLE,
                Optional.of("vorstand@musterverein.test")));
        assertDoesNotThrow(() -> TenancyStartupValidator.validateSetupOwner(TenancyConfig.Mode.SINGLE,
                Optional.empty()));
        assertDoesNotThrow(() -> TenancyStartupValidator.validateSetupOwner(TenancyConfig.Mode.MULTI,
                Optional.empty()));
    }

    @Test
    @DisplayName("refuses a setup owner email in multi-tenant mode")
    void setupOwnerRefusedInMulti() {
        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> TenancyStartupValidator.validateSetupOwner(TenancyConfig.Mode.MULTI,
                        Optional.of("vorstand@musterverein.test")));
        assertTrue(e.getMessage().contains("HOPPS_SETUP_OWNER_EMAIL"));
    }

    @Test
    @DisplayName("refuses a setup owner value that is not an email address")
    void setupOwnerMustBeAnEmail() {
        for (String value : new String[] { "vorstand", "@musterverein.test", "vorstand@", "a@b@c", "vor stand@x.de" }) {
            assertThrows(IllegalStateException.class,
                    () -> TenancyStartupValidator.validateSetupOwner(TenancyConfig.Mode.SINGLE, Optional.of(value)),
                    value);
        }
    }
}
