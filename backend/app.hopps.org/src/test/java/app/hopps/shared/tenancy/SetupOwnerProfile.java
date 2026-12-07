package app.hopps.shared.tenancy;

import io.quarkus.test.junit.QuarkusTestProfile;

import java.util.Map;

/**
 * A single-tenant installation whose initial setup the operator reserved for one owner account. The address is written
 * in mixed case to show that it is compared case-insensitively.
 */
public class SetupOwnerProfile implements QuarkusTestProfile {

    public static final String OWNER_EMAIL = "vorstand@musterverein.test";

    @Override
    public Map<String, String> getConfigOverrides() {
        return Map.of(
                "hopps.tenancy.mode", "single",
                "hopps.setup.owner-email", "Vorstand@Musterverein.test",
                "app.hopps.testdata.enabled", "false");
    }
}
