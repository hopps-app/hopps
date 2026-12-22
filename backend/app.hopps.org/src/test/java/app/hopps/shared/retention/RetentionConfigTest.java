package app.hopps.shared.retention;

import io.quarkus.runtime.configuration.DurationConverter;
import io.smallrye.config.EnvConfigSource;
import io.smallrye.config.SmallRyeConfigBuilder;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RetentionConfigTest {

    @Test
    @DisplayName("keeps everything when no period is set")
    void notSetMeansKept() {
        RetentionConfig config = configFromEnv(Map.of());

        assertEquals(Optional.empty(), config.memberActivity());
        assertEquals(Optional.empty(), config.adminAccessLog());
        assertDoesNotThrow(() -> RetentionStartupValidator.validate(config));
    }

    @Test
    @DisplayName("keeps everything when the variables are empty, as Compose passes them")
    void emptyMeansKept() {
        RetentionConfig config = configFromEnv(Map.of(
                "HOPPS_RETENTION_MEMBER_ACTIVITY", "",
                "HOPPS_RETENTION_ADMIN_ACCESS_LOG", ""));

        assertEquals(Optional.empty(), config.memberActivity());
        assertEquals(Optional.empty(), config.adminAccessLog());
        assertDoesNotThrow(() -> RetentionStartupValidator.validate(config));
    }

    @Test
    @DisplayName("reads the periods from the environment variables")
    void fromEnvironment() {
        RetentionConfig config = configFromEnv(Map.of(
                "HOPPS_RETENTION_MEMBER_ACTIVITY", "90d",
                "HOPPS_RETENTION_ADMIN_ACCESS_LOG", "365d"));

        assertEquals(Optional.of(Duration.ofDays(90)), config.memberActivity());
        assertEquals(Optional.of(Duration.ofDays(365)), config.adminAccessLog());
        assertDoesNotThrow(() -> RetentionStartupValidator.validate(config));
    }

    @Test
    @DisplayName("refuses a number without unit, which is read as seconds")
    void refusesBareNumber() {
        RetentionConfig config = configFromEnv(Map.of("HOPPS_RETENTION_ADMIN_ACCESS_LOG", "365"));

        assertEquals(Optional.of(Duration.ofSeconds(365)), config.adminAccessLog());
        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> RetentionStartupValidator.validate(config));
        assertTrue(e.getMessage().contains("HOPPS_RETENTION_ADMIN_ACCESS_LOG"));
    }

    @Test
    @DisplayName("refuses a period of zero days")
    void refusesZero() {
        RetentionConfig config = configFromEnv(Map.of("HOPPS_RETENTION_ADMIN_ACCESS_LOG", "0d"));

        assertThrows(IllegalStateException.class, () -> RetentionStartupValidator.validate(config));
    }

    @Test
    @DisplayName("refuses a member activity period shorter than the admin activity charts")
    void refusesActivityShorterThanCharts() {
        int days = RetentionStartupValidator.ACTIVITY_CHART_DAYS;

        RetentionConfig tooShort = configFromEnv(Map.of("HOPPS_RETENTION_MEMBER_ACTIVITY", (days - 1) + "d"));
        RetentionConfig enough = configFromEnv(Map.of("HOPPS_RETENTION_MEMBER_ACTIVITY", days + "d"));

        assertThrows(IllegalStateException.class, () -> RetentionStartupValidator.validate(tooShort));
        assertDoesNotThrow(() -> RetentionStartupValidator.validate(enough));
    }

    static RetentionConfig configFromEnv(Map<String, String> env) {
        return new SmallRyeConfigBuilder()
                .withConverter(Duration.class, 200, new DurationConverter())
                .withMapping(RetentionConfig.class)
                .withSources(new EnvConfigSource(env, 300))
                .build()
                .getConfigMapping(RetentionConfig.class);
    }
}
