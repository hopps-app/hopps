package app.hopps.shared.security;

import app.hopps.member.domain.Member;
import app.hopps.member.domain.Role;
import app.hopps.member.repository.MemberRepository;
import app.hopps.organization.repository.OrganizationRepository;
import app.hopps.shared.bootstrap.TestdataBootstrapper;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import jakarta.inject.Inject;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * With {@code quarkus.http.root-path} set, the organization prefix sits behind the root path:
 * {@code /api/v/{slug}/organization/my}. The prefix is taken from the path below the root path, and the request is
 * served under the root path as before.
 */
@QuarkusTest
@TestProfile(OrganizationPathPrefixRootPathTests.RootPath.class)
@TestSecurity(user = "emanuel_urban@domain.none")
@OidcSecurity(claims = @Claim(key = "sub", value = OrganizationPathPrefixRootPathTests.EMANUEL))
class OrganizationPathPrefixRootPathTests {

    static final String EMANUEL = "00000000-0000-0000-0000-000000000002";
    private static final String ROOT_PATH = "/api";

    private static final String GRUENES_HERZ = "gruenes-herz-ev";
    private static final String BUEHNEFREI = "buehnefrei-ev";
    private static final String KAELTEKRIEGER = "kaeltekrieger";

    public static class RootPath implements QuarkusTestProfile {
        @Override
        public Map<String, String> getConfigOverrides() {
            return Map.of("quarkus.http.root-path", ROOT_PATH);
        }
    }

    @Inject
    Flyway flyway;

    @Inject
    TestdataBootstrapper testdataBootstrapper;

    @Inject
    OrganizationRepository organizationRepository;

    @Inject
    MemberRepository memberRepository;

    @BeforeEach
    void setUp() {
        flyway.clean();
        flyway.migrate();
        testdataBootstrapper.loadTestdata();

        QuarkusTransaction.requiringNew().run(() -> {
            Member emanuel = memberRepository.findByKeycloakId(EMANUEL);
            emanuel.addOrganization(organizationRepository.findBySlug(BUEHNEFREI), Role.VIEWER);
        });
    }

    @Test
    void prefixBehindTheRootPathSelectsOrganization() {
        given().basePath(ROOT_PATH)
                .get("/v/" + BUEHNEFREI + "/organization/my")
                .then()
                .statusCode(200)
                .body("slug", is(BUEHNEFREI));

        given().basePath(ROOT_PATH)
                .queryParam("size", 1)
                .get("/v/" + BUEHNEFREI + "/transactions")
                .then()
                .statusCode(200)
                .body("size()", is(1));
    }

    @Test
    void prefixBehindTheRootPathIsChecked() {
        given().basePath(ROOT_PATH)
                .get("/v/" + KAELTEKRIEGER + "/organization/my")
                .then()
                .statusCode(403)
                .body("code", is(OrganizationNotAccessibleException.CODE));
    }

    @Test
    void withoutPrefixUnderTheRootPathStillWorks() {
        given().basePath(ROOT_PATH)
                .get("/organization/my")
                .then()
                .statusCode(200)
                .body("slug", is(GRUENES_HERZ));
    }

    @Test
    void prefixInFrontOfTheRootPathIsNotServed() {
        // The root path comes first; a prefix before it is an unknown path.
        given().basePath("")
                .get("/v/" + BUEHNEFREI + ROOT_PATH + "/organization/my")
                .then()
                .statusCode(404);
    }

    @Test
    void rootPathIsNormalized() {
        assertEquals("", OrganizationPathPrefix.normalizedRootPath("/"));
        assertEquals("", OrganizationPathPrefix.normalizedRootPath(null));
        assertEquals("/api", OrganizationPathPrefix.normalizedRootPath("/api/"));
        assertEquals("/api", OrganizationPathPrefix.normalizedRootPath("api"));
        assertEquals("/api/v1", OrganizationPathPrefix.normalizedRootPath("/api/v1"));
    }
}
