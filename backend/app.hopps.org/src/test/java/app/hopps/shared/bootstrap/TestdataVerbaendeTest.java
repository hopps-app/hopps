package app.hopps.shared.bootstrap;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * The sample association lives in the dev data only: the tests load {@code testdata.yaml} alone and count its data.
 */
class TestdataVerbaendeTest {

    @Test
    @DisplayName("the test data has no association")
    void noAssociationInTheTestData() throws IOException {
        assertNull(load("testdata/testdata.yaml").getVerbaende());
    }

    @Test
    @DisplayName("the dev data adds the sample association with its district, organizations and manager")
    void sampleAssociationInTheDevData() throws IOException {
        TestdataConfig config = load("testdata/testdata.yaml");
        config.merge(load("testdata/testdata-dev.yaml"));

        List<TestdataConfig.VerbandData> verbaende = config.getVerbaende();
        assertNotNull(verbaende);
        assertEquals(List.of("landesverband-beispiel", "bezirk-nord"),
                verbaende.stream().map(TestdataConfig.VerbandData::getSlug).toList());

        TestdataConfig.VerbandData landesverband = verbaende.get(0);
        assertEquals("Landesverband Beispiel", landesverband.getName());
        assertNull(landesverband.getParentId());
        // gruenes-herz-ev, managed by alice
        assertEquals(List.of(2L), landesverband.getOrganizationIds());
        assertEquals(List.of(21L), landesverband.getManagerIds());

        TestdataConfig.VerbandData bezirk = verbaende.get(1);
        assertEquals("Bezirk Nord", bezirk.getName());
        assertEquals(landesverband.getId(), bezirk.getParentId());
        // kaeltekrieger
        assertEquals(List.of(3L), bezirk.getOrganizationIds());
        assertEquals(2L, config.getSequences().get("verband_seq"));
    }

    private static TestdataConfig load(String location) throws IOException {
        try (InputStream in = Thread.currentThread().getContextClassLoader().getResourceAsStream(location)) {
            assertNotNull(in, location);
            return new Yaml().loadAs(in, TestdataConfig.class);
        }
    }
}
