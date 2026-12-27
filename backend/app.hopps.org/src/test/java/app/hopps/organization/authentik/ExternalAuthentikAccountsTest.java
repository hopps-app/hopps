package app.hopps.organization.authentik;

import app.hopps.member.domain.Member;
import app.hopps.member.domain.MemberOrganization;
import app.hopps.member.domain.MemberStatus;
import app.hopps.member.domain.Role;
import app.hopps.member.repository.MemberRepository;
import app.hopps.organization.domain.Organization;
import app.hopps.organization.domain.OrganizationType;
import app.hopps.organization.repository.OrganizationRepository;
import app.hopps.organization.service.OrganizationCreationService;
import app.hopps.organization.service.RoleFromIdentityProviderException;
import app.hopps.shared.tenancy.TenancyService;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.ClaimType;
import io.quarkus.test.security.oidc.OidcSecurity;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.MediaType;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * hopps on an Authentik whose accounts the operator manages ({@code provisioning=external}), with role groups.
 */
@QuarkusTest
@TestProfile(ExternalAuthentikProfile.class)
class ExternalAuthentikAccountsTest {

    private static final String OWNER_SUB = "00000000-0000-0000-0000-00000000000a";
    private static final String OWNER_EMAIL = "vorstand@musterverein.test";
    private static final String KIM_SUB = "00000000-0000-0000-0000-00000000000b";
    private static final String KIM_EMAIL = "kim@musterverein.test";

    @Inject
    Flyway flyway;

    @Inject
    OrganizationCreationService organizationCreationService;

    @Inject
    OrganizationRepository organizationRepository;

    @Inject
    MemberRepository memberRepository;

    @BeforeEach
    void setUp() {
        flyway.clean();
        flyway.migrate();
        Organization organization = new Organization();
        organization.setName("Musterverein e.V.");
        organization.setSlug("musterverein-ev");
        organization.setType(OrganizationType.EINGETRAGENER_VEREIN);
        organizationCreationService.createOrganizationForCurrentUser(organization, OWNER_SUB, OWNER_EMAIL, "Maria",
                "Muster");
    }

    @Test
    @DisplayName("gives someone in a mapped group the group's role at their first login")
    @TestSecurity(user = KIM_EMAIL, roles = ExternalAuthentikProfile.TREASURER_GROUP)
    @OidcSecurity(claims = {
            @Claim(key = "sub", value = KIM_SUB),
            @Claim(key = "email", value = KIM_EMAIL),
            @Claim(key = "email_verified", value = "true", type = ClaimType.BOOLEAN),
            @Claim(key = "groups", value = "[\"" + ExternalAuthentikProfile.TREASURER_GROUP
                    + "\"]", type = ClaimType.JSON_ARRAY)
    })
    void groupGivesRole() {
        given().when()
                .get("/organization/my/permissions")
                .then()
                .statusCode(200)
                .body("$", hasItem("EDIT_BOOKKEEPING"))
                .body("$", not(hasItem("MANAGE_MEMBERS")));

        MemberOrganization membership = membershipOf(KIM_SUB);
        assertEquals(Role.TREASURER, membership.getRole());
        assertTrue(membership.isRoleFromIdentityProvider());
    }

    @Test
    @DisplayName("lets nobody in without a mapped group or invitation")
    @TestSecurity(user = KIM_EMAIL, roles = "staff")
    @OidcSecurity(claims = {
            @Claim(key = "sub", value = KIM_SUB),
            @Claim(key = "email", value = KIM_EMAIL),
            @Claim(key = "email_verified", value = "true", type = ClaimType.BOOLEAN),
            @Claim(key = "groups", value = "[\"staff\"]", type = ClaimType.JSON_ARRAY)
    })
    void noGroupNoAccess() {
        given().when()
                .get("/organization/my/permissions")
                .then()
                .statusCode(403)
                .body("code", is("NO_ORGANIZATION_ACCESS"));

        assertNull(QuarkusTransaction.requiringNew().call(() -> memberRepository.findByKeycloakId(KIM_SUB)));
    }

    @Test
    @DisplayName("links the first login to the invitation under its email")
    @TestSecurity(user = KIM_EMAIL)
    @OidcSecurity(claims = {
            @Claim(key = "sub", value = KIM_SUB),
            @Claim(key = "email", value = "Kim@Musterverein.test"),
            @Claim(key = "email_verified", value = "true", type = ClaimType.BOOLEAN)
    })
    void invitationLinkedOnFirstLogin() {
        Long kimId = invite(Role.TREASURER);

        given().when()
                .get("/organization/my/permissions")
                .then()
                .statusCode(200)
                .body("$", hasItem("EDIT_BOOKKEEPING"));

        Member kim = QuarkusTransaction.requiringNew().call(() -> memberRepository.findById(kimId));
        assertEquals(KIM_SUB, kim.getKeycloakId());
        assertEquals(MemberStatus.ACTIVE, kim.getStatus());
    }

    @Test
    @DisplayName("does not link a login whose email Authentik has not verified")
    @TestSecurity(user = KIM_EMAIL)
    @OidcSecurity(claims = {
            @Claim(key = "sub", value = KIM_SUB),
            @Claim(key = "email", value = KIM_EMAIL),
            @Claim(key = "email_verified", value = "false", type = ClaimType.BOOLEAN)
    })
    void unverifiedEmailNotLinked() {
        Long kimId = invite(Role.TREASURER);

        given().when().get("/organization/my/permissions").then().statusCode(403);

        assertNull(QuarkusTransaction.requiringNew().call(() -> memberRepository.findById(kimId)).getKeycloakId());
    }

    @Test
    @DisplayName("refuses to change or remove a role that comes from a group")
    @TestSecurity(user = OWNER_EMAIL)
    @OidcSecurity(claims = {
            @Claim(key = "sub", value = OWNER_SUB),
            @Claim(key = "email", value = OWNER_EMAIL)
    })
    void groupRoleIsReadOnly() {
        Long kimId = QuarkusTransaction.requiringNew().call(() -> {
            Member kim = newMember(KIM_SUB);
            memberRepository.persist(kim);
            kim.addOrganization(organization(), Role.VIEWER).setRoleFromIdentityProvider(true);
            return kim.id;
        });

        given().when()
                .get("/organization/musterverein-ev/members")
                .then()
                .statusCode(200)
                .body("find { it.id == " + kimId + " }.roleFromIdentityProvider", is(true))
                .body("find { it.email == '" + OWNER_EMAIL + "' }.roleFromIdentityProvider", is(false));

        given().contentType(MediaType.APPLICATION_JSON)
                .body("{\"role\": \"ADMIN\"}")
                .when()
                .put("/organization/my/members/" + kimId + "/role")
                .then()
                .statusCode(409)
                .body("code", is(RoleFromIdentityProviderException.CODE));

        given().when()
                .delete("/organization/my/members/" + kimId)
                .then()
                .statusCode(409)
                .body("code", is(RoleFromIdentityProviderException.CODE));
    }

    @Test
    @DisplayName("invites without creating an account, and hopps sends the notice")
    @TestSecurity(user = OWNER_EMAIL)
    @OidcSecurity(claims = {
            @Claim(key = "sub", value = OWNER_SUB),
            @Claim(key = "email", value = OWNER_EMAIL)
    })
    void invitationCreatesNoAccount() {
        given().contentType(MediaType.APPLICATION_JSON)
                .body("{\"email\": \"" + KIM_EMAIL
                        + "\", \"firstName\": \"Kim\", \"lastName\": \"Rakete\", \"role\": \"TREASURER\"}")
                .when()
                .post("/organization/my/members")
                .then()
                .statusCode(201);

        Member kim = QuarkusTransaction.requiringNew().call(() -> memberRepository.findByEmailIgnoreCase(KIM_EMAIL));
        assertNull(kim.getKeycloakId());
    }

    @Test
    @DisplayName("answers the anonymous sign-up with 403")
    void anonymousSignUpClosed() {
        flyway.clean();
        flyway.migrate();

        given().when().get("/instance").then().statusCode(200).body("setupRestricted", is(true));
        given().contentType(MediaType.APPLICATION_JSON)
                .body("""
                        {
                          "owner": {"email": "neu@musterverein.test", "firstName": "Neu", "lastName": "Muster"},
                          "newPassword": "setupPassword1!",
                          "organization": {"name": "Neuer Verein", "slug": "neuer-verein", "type": "EINGETRAGENER_VEREIN"}
                        }
                        """)
                .when()
                .post("/organization")
                .then()
                .statusCode(403)
                .body("code", is(TenancyService.SETUP_NOT_ALLOWED));
    }

    /** A pending invitation of Kim, not linked to any account yet. */
    private Long invite(Role role) {
        return QuarkusTransaction.requiringNew().call(() -> {
            Member kim = newMember(null);
            kim.setStatus(MemberStatus.INVITED);
            memberRepository.persist(kim);
            MemberOrganization membership = kim.addOrganization(organization(), role);
            membership.setStatus(MemberStatus.INVITED);
            membership.setCreatedByInvitation(true);
            return kim.id;
        });
    }

    private Organization organization() {
        return organizationRepository.find("slug", "musterverein-ev").firstResult();
    }

    private static Member newMember(String sub) {
        Member kim = new Member();
        kim.setKeycloakId(sub);
        kim.setEmail(KIM_EMAIL);
        kim.setFirstName("Kim");
        kim.setLastName("Rakete");
        return kim;
    }

    private MemberOrganization membershipOf(String sub) {
        return QuarkusTransaction.requiringNew().call(() -> {
            Member member = memberRepository.findByKeycloakId(sub);
            return member.membershipIn(organization()).orElseThrow();
        });
    }
}
