package app.hopps.organization.api;

import app.hopps.member.domain.Member;
import app.hopps.member.domain.MemberStatus;
import app.hopps.member.repository.MemberRepository;
import app.hopps.member.service.PlatformAdminMembers;
import app.hopps.shared.bootstrap.TestdataBootstrapper;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Opening an organization for support access from the admin portal: who may, that it is recorded, and that the admin
 * becomes a person hopps knows, without becoming a member.
 */
@QuarkusTest
class AdminSupportAccessTests {

    private static final String PATH = "/admin/organizations";
    /** buehnefrei-ev of the testdata. */
    private static final long ORG_ID = 4;
    private static final String ORG_SLUG = "buehnefrei-ev";
    private static final String ADMIN_EMAIL = "petra.plattform@example.test";
    private static final String ADMIN_SUB = "00000000-0000-0000-0000-0000000000ad";
    private static final String ALICE_EMAIL = "alice@example.test";

    @Inject
    Flyway flyway;

    @Inject
    TestdataBootstrapper testdataBootstrapper;

    @Inject
    EntityManager entityManager;

    @Inject
    MemberRepository memberRepository;

    @BeforeEach
    void cleanDatabase() {
        flyway.clean();
        flyway.migrate();
        testdataBootstrapper.loadTestdata();
    }

    @Test
    @DisplayName("should reject an anonymous caller with 401")
    void shouldRejectAnonymous() {
        given().post(PATH + "/" + ORG_ID + "/support-access").then().statusCode(401);
    }

    @Test
    @DisplayName("should reject a non-admin with 403 and record nothing")
    @TestSecurity(user = "member@example.test", roles = { "user" })
    @OidcSecurity(claims = @Claim(key = "sub", value = ADMIN_SUB))
    void shouldRejectNonAdmin() {
        given().post(PATH + "/" + ORG_ID + "/support-access").then().statusCode(403);

        assertEquals(0L, auditCount());
        assertNull(adminMember());
    }

    @Test
    @DisplayName("should answer 404 for an unknown or deleted organization and record nothing")
    @TestSecurity(user = ADMIN_EMAIL, roles = { "admin" })
    @OidcSecurity(claims = { @Claim(key = "sub", value = ADMIN_SUB), @Claim(key = "email", value = ADMIN_EMAIL) })
    void shouldNotOpenUnknownOrDeleted() {
        given().post(PATH + "/999999/support-access").then().statusCode(404);

        QuarkusTransaction.requiringNew()
                .run(() -> entityManager
                        .createNativeQuery("update Organization set deleted_at = :now where id = :id")
                        .setParameter("now", Instant.now())
                        .setParameter("id", ORG_ID)
                        .executeUpdate());
        given().post(PATH + "/" + ORG_ID + "/support-access").then().statusCode(404);

        assertEquals(0L, auditCount());
    }

    @Test
    @DisplayName("should record the opening, make the admin a person without membership, and let them in")
    @TestSecurity(user = ADMIN_EMAIL, roles = { "admin" })
    @OidcSecurity(claims = { @Claim(key = "sub", value = ADMIN_SUB), @Claim(key = "email", value = ADMIN_EMAIL),
            @Claim(key = "given_name", value = "Petra"), @Claim(key = "family_name", value = "Plattform") })
    void shouldRecordAndLetIn() {
        // Before the first opening hopps does not know the admin: no organization is reachable.
        given().get("/v/" + ORG_SLUG + "/organization/my").then().statusCode(403);

        given().post(PATH + "/" + ORG_ID + "/support-access")
                .then()
                .statusCode(200)
                .body("slug", is(ORG_SLUG))
                .body("name", is("Theatervereine Bühnefrei e.V."));

        assertEquals(1L, auditCount());
        assertEquals(ADMIN_SUB, auditColumn("actor_keycloak_id"));
        assertEquals(ADMIN_EMAIL, auditColumn("actor_email"));
        assertEquals(String.valueOf(ORG_ID), auditColumn("organization_id"));
        assertEquals(ORG_SLUG, auditColumn("organization_slug"));

        Member admin = adminMember();
        assertNotNull(admin);
        assertEquals("Petra", admin.getFirstName());
        assertEquals("Plattform", admin.getLastName());
        assertEquals(ADMIN_EMAIL, admin.getEmail());
        assertEquals(MemberStatus.ACTIVE, admin.getStatus());
        assertTrue(QuarkusTransaction.requiringNew()
                .call(() -> memberRepository.findByKeycloakId(ADMIN_SUB).getMemberships().isEmpty()));

        given().get("/v/" + ORG_SLUG + "/organization/my")
                .then()
                .statusCode(200)
                .body("slug", is(ORG_SLUG));
        given().get("/v/" + ORG_SLUG + "/member/me")
                .then()
                .statusCode(200)
                .body("supportAccess", is(true));

        // A second opening is recorded again and keeps the one person.
        given().post(PATH + "/" + ORG_ID + "/support-access").then().statusCode(200);
        assertEquals(2L, auditCount());
        assertEquals(1L, QuarkusTransaction.requiringNew()
                .call(() -> memberRepository.count("keycloakId", ADMIN_SUB)));
    }

    @Test
    @DisplayName("should not take over a person who has the admin's e-mail address under another login")
    @TestSecurity(user = ALICE_EMAIL, roles = { "admin" })
    @OidcSecurity(claims = { @Claim(key = "sub", value = ADMIN_SUB), @Claim(key = "email", value = ALICE_EMAIL) })
    void shouldNotTakeOverAnotherPerson() {
        given().post(PATH + "/" + ORG_ID + "/support-access")
                .then()
                .statusCode(409)
                .body("code", is(PlatformAdminMembers.EMAIL_IN_USE));

        assertEquals(0L, auditCount());
        assertNull(adminMember());
    }

    @Test
    @DisplayName("should refuse an admin account without an e-mail address with 409 and record nothing")
    @TestSecurity(user = "admin", roles = { "admin" })
    @OidcSecurity(claims = { @Claim(key = "sub", value = ADMIN_SUB),
            @Claim(key = "preferred_username", value = "admin") })
    void shouldRefuseAccountWithoutEmail() {
        given().post(PATH + "/" + ORG_ID + "/support-access")
                .then()
                .statusCode(409)
                .body("code", is(PlatformAdminMembers.EMAIL_MISSING));

        assertEquals(0L, auditCount());
        assertNull(adminMember());
    }

    private Member adminMember() {
        return QuarkusTransaction.requiringNew().call(() -> memberRepository.findByKeycloakId(ADMIN_SUB));
    }

    private long auditCount() {
        return QuarkusTransaction.requiringNew()
                .call(() -> ((Number) entityManager
                        .createNativeQuery("select count(*) from support_access_audit")
                        .getSingleResult()).longValue());
    }

    private String auditColumn(String column) {
        return QuarkusTransaction.requiringNew()
                .call(() -> String.valueOf(entityManager
                        .createNativeQuery("select " + column + " from support_access_audit")
                        .getSingleResult()));
    }
}
