package app.hopps.organization.api;

import app.hopps.member.domain.Member;
import app.hopps.member.domain.MemberStatus;
import app.hopps.member.repository.MemberRepository;
import app.hopps.organization.service.KeycloakIdentityProvisioningService;
import app.hopps.organization.repository.OrganizationRepository;
import app.hopps.shared.tenancy.SingleTenantProfile;
import app.hopps.verband.domain.Verband;
import app.hopps.verband.domain.VerbandManager;
import app.hopps.verband.repository.VerbandManagerRepository;
import app.hopps.verband.repository.VerbandRepository;
import app.hopps.verband.service.VerbandAccess;
import app.hopps.shared.tenancy.TenancyService;
import app.hopps.shared.security.NoOrganizationAccessException;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import io.quarkus.test.junit.mockito.InjectSpy;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.keycloak.admin.client.Keycloak;
import org.keycloak.admin.client.resource.UsersResource;

import java.util.List;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;

/**
 * The organization API as seen by a self-hosted, single-tenant installation: one initial setup, then invitations only.
 */
@QuarkusTest
@TestProfile(SingleTenantProfile.class)
class SingleTenantOrganizationResourceTest {

    private static final String SETUP_BODY = """
            {
              "owner": {"email": "vorstand@musterverein.test", "firstName": "Maria", "lastName": "Muster"},
              "newPassword": "setupPassword1!",
              "organization": {"name": "Musterverein e.V.", "slug": "musterverein-ev", "type": "EINGETRAGENER_VEREIN"}
            }
            """;

    private static final String INVITED_EMAIL = "eingeladen@musterverein.test";
    private static final String CORRECTED_EMAIL = "korrigiert@musterverein.test";
    private static final String SET_PASSWORD_LINK = "https://idp.example.test/set-password";

    @Inject
    Flyway flyway;

    @InjectSpy
    KeycloakIdentityProvisioningService identityProvisioning;

    @Inject
    Keycloak keycloak;

    @Inject
    MemberRepository memberRepository;

    @Inject
    OrganizationRepository organizationRepository;

    @Inject
    VerbandRepository verbandRepository;

    @Inject
    VerbandManagerRepository verbandManagerRepository;

    @Inject
    VerbandAccess verbandAccess;

    @Inject
    @ConfigProperty(name = "app.hopps.org.auth.realm-name")
    String realmName;

    @BeforeEach
    void cleanDatabase() {
        flyway.clean();
        flyway.migrate();
        // The setup provisions a Keycloak account, which outlives the database reset between tests.
        for (String email : List.of("vorstand@musterverein.test", "zweiter@musterverein.test", INVITED_EMAIL,
                CORRECTED_EMAIL)) {
            UsersResource users = keycloak.realm(realmName).users();
            users.searchByEmail(email, true).forEach(user -> users.delete(user.getId()).close());
        }
    }

    private void setUpOrganization() {
        given()
                .contentType(MediaType.APPLICATION_JSON)
                .body(SETUP_BODY)
                .when()
                .post("/organization")
                .then()
                .statusCode(201)
                .body("slug", is("musterverein-ev"));
    }

    @Test
    @DisplayName("reports the pending setup, then the organization once it exists")
    void instanceReflectsSetup() {
        given()
                .when()
                .get("/instance")
                .then()
                .statusCode(200)
                .body("tenancy", is("SINGLE"))
                .body("setupRequired", is(true))
                .body("organizationName", nullValue())
                .body("setupRestricted", is(false))
                .body("setupAllowed", is(true));

        setUpOrganization();

        given()
                .when()
                .get("/instance")
                .then()
                .statusCode(200)
                .body("tenancy", is("SINGLE"))
                .body("setupRequired", is(false))
                .body("organizationName", is("Musterverein e.V."));
    }

    @Test
    @DisplayName("closes sign-up once the organization exists")
    void signUpClosesAfterSetup() {
        setUpOrganization();

        given()
                .contentType(MediaType.APPLICATION_JSON)
                .body(SETUP_BODY.replace("musterverein-ev", "zweiter-verein").replace("vorstand@", "zweiter@"))
                .when()
                .post("/organization")
                .then()
                .statusCode(403)
                .body("code", is(TenancyService.SETUP_COMPLETE));
    }

    private static final String MY_ORGANIZATION_BODY = """
            {"name": "Eigener Verein", "slug": "eigener-verein", "type": "EINGETRAGENER_VEREIN"}
            """;

    @Test
    @DisplayName("lets an account the identity provider already knows do the initial setup")
    @TestSecurity(user = "someone@example.test")
    @OidcSecurity(claims = {
            @Claim(key = "sub", value = "11111111-2222-3333-4444-555555555555"),
            @Claim(key = "email", value = "someone@example.test")
    })
    void existingAccountDoesSetup() {
        given()
                .contentType(MediaType.APPLICATION_JSON)
                .body(MY_ORGANIZATION_BODY)
                .when()
                .post("/organization/my")
                .then()
                .statusCode(201)
                .body("slug", is("eigener-verein"));

        given()
                .when()
                .get("/instance")
                .then()
                .statusCode(200)
                .body("setupRequired", is(false))
                .body("organizationName", is("Eigener Verein"));
    }

    @Test
    @DisplayName("never lets a logged-in user create an organization once the setup is done")
    @TestSecurity(user = "someone@example.test")
    @OidcSecurity(claims = {
            @Claim(key = "sub", value = "11111111-2222-3333-4444-555555555555"),
            @Claim(key = "email", value = "someone@example.test")
    })
    void noSelfServiceOrganizationsAfterSetup() {
        setUpOrganization();

        given()
                .contentType(MediaType.APPLICATION_JSON)
                .body(MY_ORGANIZATION_BODY)
                .when()
                .post("/organization/my")
                .then()
                .statusCode(403)
                .body("code", is(TenancyService.SETUP_COMPLETE));
    }

    @Test
    @DisplayName("tells a logged-in account without a membership that it has no access")
    @TestSecurity(user = "stranger@example.test")
    @OidcSecurity(claims = {
            @Claim(key = "sub", value = "99999999-9999-9999-9999-999999999999"),
            @Claim(key = "email", value = "stranger@example.test")
    })
    void strangerHasNoAccess() {
        given()
                .when()
                .get("/organization/my")
                .then()
                .statusCode(403)
                .body("code", is(NoOrganizationAccessException.CODE));
    }

    @Test
    @DisplayName("hides the SaaS-only admin API")
    @TestSecurity(user = "admin@example.test", roles = { "admin" })
    void adminApiIsGone() {
        given()
                .when()
                .get("/admin/organizations")
                .then()
                .statusCode(404);

        given()
                .when()
                .get("/admin/dashboard")
                .then()
                .statusCode(404);
        given()
                .when()
                .get("/admin/verbaende")
                .then()
                .statusCode(404);
        given()
                .when()
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"name\":\"Landesverband\",\"slug\":\"landesverband\"}")
                .post("/admin/verbaende")
                .then()
                .statusCode(404);
        given()
                .when()
                .post("/admin/verbaende/landesverband/organizations/1")
                .then()
                .statusCode(404);
        // The organization prefix is taken off before the tenancy filter looks at the path.
        given()
                .when()
                .get("/v/musterverein-ev/admin/organizations")
                .then()
                .statusCode(404);
    }

    @Test
    @DisplayName("ignores an association the organization is attached to: no access through it, owners can be made")
    @TestSecurity(user = "someone@example.test")
    @OidcSecurity(claims = {
            @Claim(key = "sub", value = "11111111-2222-3333-4444-555555555555"),
            @Claim(key = "email", value = "someone@example.test")
    })
    void associationsStayOff() {
        given()
                .contentType(MediaType.APPLICATION_JSON)
                .body(MY_ORGANIZATION_BODY)
                .when()
                .post("/organization/my")
                .then()
                .statusCode(201);
        Member someone = QuarkusTransaction.requiringNew().call(() -> {
            Verband landesverband = new Verband("Landesverband Test", "landesverband-test", null);
            verbandRepository.persist(landesverband);
            organizationRepository.findBySlug("eigener-verein").setVerband(landesverband);
            Member manager = memberRepository.findByEmail("someone@example.test");
            verbandManagerRepository.persist(new VerbandManager(landesverband, manager));
            return manager;
        });

        assertTrue(verbandAccess.managedVerbandIds(someone).isEmpty());
        given()
                .when()
                .get("/organization/my/verband-access")
                .then()
                .statusCode(200)
                .body("verband", nullValue())
                .body("managers", empty());
        given()
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"firstName\": \"Olga\", \"lastName\": \"Owner\", \"email\": \"" + INVITED_EMAIL
                        + "\", \"role\": \"OWNER\"}")
                .when()
                .post("/organization/my/members")
                .then()
                .statusCode(201)
                .body("role", is("OWNER"));
    }

    @Test
    @DisplayName("hides the association API")
    @TestSecurity(user = "someone@example.test")
    void associationApiIsGone() {
        given().when().get("/verbaende/mine").then().statusCode(404);
        given().when().get("/verbaende/landesverband-beispiel").then().statusCode(404);
        given().when()
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"name\":\"Bezirk\",\"slug\":\"bezirk\"}")
                .post("/verbaende/landesverband-beispiel/unterverbaende")
                .then()
                .statusCode(404);
        given().when().get("/v/musterverein-ev/verbaende/mine").then().statusCode(404);
        given().when().get("/verbaende/landesverband-beispiel/category-groups").then().statusCode(404);
        given().when()
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"name\":\"Kostenstellen\"}")
                .post("/verbaende/landesverband-beispiel/category-groups")
                .then()
                .statusCode(404);
    }

    @Test
    @DisplayName("hands the inviting admin the set-password link when the invitation could not be emailed")
    @TestSecurity(user = "someone@example.test")
    @OidcSecurity(claims = {
            @Claim(key = "sub", value = "11111111-2222-3333-4444-555555555555"),
            @Claim(key = "email", value = "someone@example.test")
    })
    void handsOutTheSetupLinkWithOneOrganization() {
        given()
                .contentType(MediaType.APPLICATION_JSON)
                .body(MY_ORGANIZATION_BODY)
                .when()
                .post("/organization/my")
                .then()
                .statusCode(201);
        // Authentik without an email stage: nothing is emailed, a set-password link comes back instead.
        doAnswer(invocation -> {
            Object created = invocation.callRealMethod();
            Member invited = invocation.getArgument(0);
            invited.setStatus(MemberStatus.INVITATION_FAILED);
            invited.setSetupLink(SET_PASSWORD_LINK);
            return created;
        }).when(identityProvisioning).inviteMember(any(), anyString());

        int id = given()
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"firstName\": \"Ina\", \"lastName\": \"Eingeladen\", \"email\": \"" + INVITED_EMAIL
                        + "\", \"role\": \"TREASURER\"}")
                .when()
                .post("/organization/my/members")
                .then()
                .statusCode(201)
                .body("status", is("INVITATION_FAILED"))
                .body("setupLink", is(SET_PASSWORD_LINK))
                .extract()
                .path("id");

        given()
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"email\": \"" + CORRECTED_EMAIL + "\"}")
                .when()
                .put("/organization/my/members/{id}", id)
                .then()
                .statusCode(200)
                .body("email", is(CORRECTED_EMAIL))
                .body("setupLink", is(SET_PASSWORD_LINK));
    }

    @Test
    @DisplayName("lets the admin correct the name of a member who works in the organization")
    @TestSecurity(user = "someone@example.test")
    @OidcSecurity(claims = {
            @Claim(key = "sub", value = "11111111-2222-3333-4444-555555555555"),
            @Claim(key = "email", value = "someone@example.test")
    })
    void correctsTheNameOfAnActiveMember() {
        given()
                .contentType(MediaType.APPLICATION_JSON)
                .body(MY_ORGANIZATION_BODY)
                .when()
                .post("/organization/my")
                .then()
                .statusCode(201);
        int id = given()
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"firstName\": \"Ina\", \"lastName\": \"Eingeladen\", \"email\": \"" + INVITED_EMAIL
                        + "\", \"role\": \"TREASURER\"}")
                .when()
                .post("/organization/my/members")
                .then()
                .statusCode(201)
                .extract()
                .path("id");
        QuarkusTransaction.requiringNew().run(() -> {
            Member ina = memberRepository.findById((long) id);
            ina.setStatus(MemberStatus.ACTIVE);
            ina.getMemberships().forEach(membership -> membership.setStatus(MemberStatus.ACTIVE));
        });

        given()
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"firstName\": \"Ines\"}")
                .when()
                .put("/organization/my/members/{id}", id)
                .then()
                .statusCode(200)
                .body("firstName", is("Ines"));

        QuarkusTransaction.requiringNew()
                .run(() -> assertEquals("Ines", memberRepository.findById((long) id).getFirstName()));
    }
}
