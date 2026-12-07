package app.hopps.organization.api;

import app.hopps.shared.tenancy.SetupOwnerProfile;
import app.hopps.shared.tenancy.TenancyService;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.MediaType;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;

/**
 * A single-tenant installation whose initial setup is reserved for the owner account the operator configured: only that
 * account may create the organization after logging in, and the anonymous sign-up is closed.
 */
@QuarkusTest
@TestProfile(SetupOwnerProfile.class)
class SetupOwnerOrganizationResourceTest {

    private static final String SIGN_UP_BODY = """
            {
              "owner": {"email": "vorstand@musterverein.test", "firstName": "Maria", "lastName": "Muster"},
              "newPassword": "setupPassword1!",
              "organization": {"name": "Musterverein e.V.", "slug": "musterverein-ev", "type": "EINGETRAGENER_VEREIN"}
            }
            """;

    private static final String MY_ORGANIZATION_BODY = """
            {"name": "Musterverein e.V.", "slug": "musterverein-ev", "type": "EINGETRAGENER_VEREIN"}
            """;

    @Inject
    Flyway flyway;

    @BeforeEach
    void cleanDatabase() {
        flyway.clean();
        flyway.migrate();
    }

    @Test
    @DisplayName("tells an anonymous caller that the setup is reserved, without offering it")
    void anonymousInstanceInfo() {
        given()
                .when()
                .get("/instance")
                .then()
                .statusCode(200)
                .body("setupRequired", is(true))
                .body("setupRestricted", is(true))
                .body("setupAllowed", is(false));
    }

    @Test
    @DisplayName("closes the anonymous sign-up, also for the owner's own address")
    void anonymousSignUpIsClosed() {
        given()
                .contentType(MediaType.APPLICATION_JSON)
                .body(SIGN_UP_BODY)
                .when()
                .post("/organization")
                .then()
                .statusCode(403)
                .body("code", is(TenancyService.SETUP_NOT_ALLOWED));
    }

    @Test
    @DisplayName("refuses the setup to a logged-in account with another email")
    @TestSecurity(user = "someone@example.test")
    @OidcSecurity(claims = {
            @Claim(key = "sub", value = "11111111-2222-3333-4444-555555555555"),
            @Claim(key = "email", value = "someone@example.test")
    })
    void otherAccountIsRefused() {
        given()
                .when()
                .get("/instance")
                .then()
                .statusCode(200)
                .body("setupRestricted", is(true))
                .body("setupAllowed", is(false));

        given()
                .contentType(MediaType.APPLICATION_JSON)
                .body(MY_ORGANIZATION_BODY)
                .when()
                .post("/organization/my")
                .then()
                .statusCode(403)
                .body("code", is(TenancyService.SETUP_NOT_ALLOWED));
    }

    @Test
    @DisplayName("lets the configured owner do the setup after logging in, then closes it")
    @TestSecurity(user = SetupOwnerProfile.OWNER_EMAIL)
    @OidcSecurity(claims = {
            @Claim(key = "sub", value = "66666666-7777-8888-9999-000000000000"),
            @Claim(key = "email", value = SetupOwnerProfile.OWNER_EMAIL)
    })
    void ownerDoesSetup() {
        given()
                .when()
                .get("/instance")
                .then()
                .statusCode(200)
                .body("setupRestricted", is(true))
                .body("setupAllowed", is(true));

        given()
                .contentType(MediaType.APPLICATION_JSON)
                .body(MY_ORGANIZATION_BODY)
                .when()
                .post("/organization/my")
                .then()
                .statusCode(201)
                .body("slug", is("musterverein-ev"));

        given()
                .when()
                .get("/instance")
                .then()
                .statusCode(200)
                .body("setupRequired", is(false))
                .body("setupRestricted", is(false))
                .body("setupAllowed", is(false))
                .body("organizationName", is("Musterverein e.V."));

        given()
                .contentType(MediaType.APPLICATION_JSON)
                .body(MY_ORGANIZATION_BODY.replace("musterverein-ev", "zweiter-verein"))
                .when()
                .post("/organization/my")
                .then()
                .statusCode(403)
                .body("code", is(TenancyService.SETUP_COMPLETE));
    }
}
