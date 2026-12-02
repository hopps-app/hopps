package app.hopps.shared.bootstrap;

import io.quarkus.test.junit.QuarkusTestProfile;

import java.util.Map;

/** Loads the dev data on top of the test data, as {@code %dev} does. */
public class DevTestdataProfile implements QuarkusTestProfile {

    @Override
    public Map<String, String> getConfigOverrides() {
        return Map.of("app.hopps.testdata.extra-location", "testdata/testdata-dev.yaml");
    }
}
