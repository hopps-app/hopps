package app.hopps.verband;

import app.hopps.member.domain.Member;
import app.hopps.member.domain.MemberStatus;
import app.hopps.member.repository.MemberRepository;
import app.hopps.member.service.PlatformAdminMembers;
import app.hopps.shared.bootstrap.TestdataBootstrapper;
import app.hopps.verband.domain.Verband;
import app.hopps.verband.domain.VerbandManager;
import app.hopps.verband.repository.VerbandManagerRepository;
import app.hopps.verband.repository.VerbandRepository;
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
import java.util.Map;

import static io.restassured.RestAssured.given;
import static io.restassured.http.ContentType.JSON;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Support access to associations: a platform admin opens an association from the admin portal (recorded), and then
 * manages it like its managers do, without an appointment and visibly as support.
 * <p>
 * Fixture: association "landesverband-test" with the sub-association "bezirk-test", which Mara manages directly. The
 * platform admin Petra manages nothing.
 */
@QuarkusTest
class VerbandSupportAccessTests {

    private static final String ADMIN_EMAIL = "petra.plattform@example.test";
    private static final String ADMIN_SUB = "00000000-0000-0000-0000-0000000000ad";
    private static final String MARA_EMAIL = "mara.manager@example.test";
    private static final String MARA_SUB = "00000000-0000-0000-0000-000000000901";
    private static final String ALICE_EMAIL = "alice@example.test";

    private static final String LANDESVERBAND = "landesverband-test";
    private static final String BEZIRK = "bezirk-test";

    @Inject
    Flyway flyway;

    @Inject
    TestdataBootstrapper testdataBootstrapper;

    @Inject
    EntityManager entityManager;

    @Inject
    MemberRepository memberRepository;

    @Inject
    VerbandRepository verbandRepository;

    @Inject
    VerbandManagerRepository verbandManagerRepository;

    private long bezirk;

    @BeforeEach
    void setUp() {
        flyway.clean();
        flyway.migrate();
        testdataBootstrapper.loadTestdata();

        QuarkusTransaction.requiringNew().run(() -> {
            Verband landesverband = new Verband("Landesverband Test", LANDESVERBAND, null);
            verbandRepository.persist(landesverband);
            Verband bezirkEntity = new Verband("Bezirk Test", BEZIRK, landesverband);
            verbandRepository.persist(bezirkEntity);

            Member mara = new Member();
            mara.setEmail(MARA_EMAIL);
            mara.setFirstName("Mara");
            mara.setLastName("Manager");
            mara.setKeycloakId(MARA_SUB);
            mara.setStatus(MemberStatus.ACTIVE);
            memberRepository.persist(mara);
            verbandManagerRepository.persist(new VerbandManager(bezirkEntity, mara));

            bezirk = bezirkEntity.id;
        });
    }

    // --- opening from the admin portal ------------------------------------------------------------------------------

    @Test
    @DisplayName("should reject an anonymous caller with 401")
    void shouldRejectAnonymous() {
        given().post("/admin/verbaende/" + BEZIRK + "/support-access").then().statusCode(401);
    }

    @Test
    @DisplayName("should reject a non-admin with 403 and record nothing")
    @TestSecurity(user = ADMIN_EMAIL, roles = { "user" })
    @OidcSecurity(claims = @Claim(key = "sub", value = ADMIN_SUB))
    void shouldRejectNonAdmin() {
        given().post("/admin/verbaende/" + BEZIRK + "/support-access").then().statusCode(403);

        assertEquals(0L, auditCount());
        assertNull(adminMember());
    }

    @Test
    @DisplayName("should answer 404 for an unknown or deleted association and record nothing")
    @TestSecurity(user = ADMIN_EMAIL, roles = { "admin" })
    @OidcSecurity(claims = { @Claim(key = "sub", value = ADMIN_SUB), @Claim(key = "email", value = ADMIN_EMAIL) })
    void shouldNotOpenUnknownOrDeleted() {
        given().post("/admin/verbaende/gibt-es-nicht/support-access").then().statusCode(404);

        QuarkusTransaction.requiringNew()
                .run(() -> entityManager.createNativeQuery("update verband set deleted_at = :now where id = :id")
                        .setParameter("now", Instant.now())
                        .setParameter("id", bezirk)
                        .executeUpdate());
        given().post("/admin/verbaende/" + BEZIRK + "/support-access").then().statusCode(404);

        assertEquals(0L, auditCount());
    }

    @Test
    @DisplayName("should record the opening, make the admin a person without appointment, and let them manage it")
    @TestSecurity(user = ADMIN_EMAIL, roles = { "admin" })
    @OidcSecurity(claims = { @Claim(key = "sub", value = ADMIN_SUB), @Claim(key = "email", value = ADMIN_EMAIL),
            @Claim(key = "given_name", value = "Petra"), @Claim(key = "family_name", value = "Plattform") })
    void shouldRecordAndLetIn() {
        // Before the first opening hopps does not know the admin.
        given().get("/verbaende/" + BEZIRK).then().statusCode(403);

        given().post("/admin/verbaende/" + BEZIRK + "/support-access")
                .then()
                .statusCode(200)
                .body("slug", is(BEZIRK))
                .body("name", is("Bezirk Test"));

        assertEquals(1L, auditCount());
        assertEquals(ADMIN_SUB, auditColumn("actor_keycloak_id"));
        assertEquals(ADMIN_EMAIL, auditColumn("actor_email"));
        assertEquals(String.valueOf(bezirk), auditColumn("verband_id"));
        assertEquals(BEZIRK, auditColumn("verband_slug"));
        assertEquals("null", auditColumn("organization_id"));

        Member admin = adminMember();
        assertNotNull(admin);
        assertEquals("Petra", admin.getFirstName());
        assertTrue(QuarkusTransaction.requiringNew()
                .call(() -> verbandManagerRepository.count("member.id", admin.id) == 0
                        && memberRepository.findByKeycloakId(ADMIN_SUB).getMemberships().isEmpty()));

        // The overview, marked as support access, with the way up that a manager of the sub-association lacks.
        given().get("/verbaende/" + BEZIRK)
                .then()
                .statusCode(200)
                .body("slug", is(BEZIRK))
                .body("canManage", is(true))
                .body("supportAccess", is(true))
                .body("parent.slug", is(LANDESVERBAND));
        // Every association, not only the opened one.
        given().get("/verbaende/" + LANDESVERBAND).then().statusCode(200).body("supportAccess", is(true));
        // The list of their own associations does not grow to every association there is.
        given().get("/verbaende/mine").then().statusCode(200).body("$", empty());

        // Managing it: managers, a sub-association, an organization.
        given().get("/verbaende/" + BEZIRK + "/managers").then().statusCode(200).body("email", contains(MARA_EMAIL));
        given().contentType(JSON)
                .body(Map.of("name", "Bezirk Süd", "slug", "bezirk-sued"))
                .post("/verbaende/" + BEZIRK + "/unterverbaende")
                .then()
                .statusCode(201);
        given().contentType(JSON)
                .body(Map.of("name", "Verein im Bezirk", "slug", "verein-im-bezirk", "type", "EINGETRAGENER_VEREIN",
                        "country", "DE"))
                .post("/verbaende/" + BEZIRK + "/vereine")
                .then()
                .statusCode(201);
        given().get("/verbaende/" + BEZIRK + "/category-groups").then().statusCode(200);

        // A second opening is recorded again and keeps the one person.
        given().post("/admin/verbaende/" + BEZIRK + "/support-access").then().statusCode(200);
        assertEquals(2L, auditCount());
        assertEquals(1L, QuarkusTransaction.requiringNew().call(() -> memberRepository.count("keycloakId", ADMIN_SUB)));
    }

    @Test
    @DisplayName("should not take over a person who has the admin's e-mail address under another login")
    @TestSecurity(user = ALICE_EMAIL, roles = { "admin" })
    @OidcSecurity(claims = { @Claim(key = "sub", value = ADMIN_SUB), @Claim(key = "email", value = ALICE_EMAIL) })
    void shouldNotTakeOverAnotherPerson() {
        given().post("/admin/verbaende/" + BEZIRK + "/support-access")
                .then()
                .statusCode(409)
                .body("code", is(PlatformAdminMembers.EMAIL_IN_USE));

        assertEquals(0L, auditCount());
    }

    // --- who has support access -------------------------------------------------------------------------------------

    @Test
    @DisplayName("should not let the same person in without the admin role")
    @TestSecurity(user = ADMIN_EMAIL, roles = { "user" })
    @OidcSecurity(claims = { @Claim(key = "sub", value = ADMIN_SUB), @Claim(key = "email", value = ADMIN_EMAIL) })
    void shouldNotLetInWithoutRole() {
        storeAdminMember();

        given().get("/verbaende/" + BEZIRK).then().statusCode(404);
        given().get("/verbaende/" + BEZIRK + "/managers").then().statusCode(404);
    }

    @Test
    @DisplayName("should not mark a manager as support access")
    @TestSecurity(user = MARA_EMAIL)
    @OidcSecurity(claims = @Claim(key = "sub", value = MARA_SUB))
    void shouldNotMarkManager() {
        given().get("/verbaende/" + BEZIRK).then().statusCode(200).body("supportAccess", is(false));
        // Without the admin role a manager of the sub-association still gets no way up.
        given().get("/verbaende/" + LANDESVERBAND).then().statusCode(404);
    }

    @Test
    @DisplayName("should not mark a platform admin who manages the association as support access")
    @TestSecurity(user = MARA_EMAIL, roles = { "admin" })
    @OidcSecurity(claims = { @Claim(key = "sub", value = MARA_SUB), @Claim(key = "email", value = MARA_EMAIL) })
    void shouldNotMarkAdminWhoManages() {
        given().get("/verbaende/" + BEZIRK).then().statusCode(200).body("supportAccess", is(false));
        given().get("/verbaende/" + LANDESVERBAND).then().statusCode(200).body("supportAccess", is(true));
    }

    private void storeAdminMember() {
        QuarkusTransaction.requiringNew().run(() -> {
            Member admin = new Member();
            admin.setEmail(ADMIN_EMAIL);
            admin.setFirstName("Petra");
            admin.setLastName("Plattform");
            admin.setKeycloakId(ADMIN_SUB);
            admin.setStatus(MemberStatus.ACTIVE);
            memberRepository.persist(admin);
        });
    }

    private Member adminMember() {
        return QuarkusTransaction.requiringNew().call(() -> memberRepository.findByKeycloakId(ADMIN_SUB));
    }

    private long auditCount() {
        return QuarkusTransaction.requiringNew()
                .call(() -> ((Number) entityManager.createNativeQuery("select count(*) from support_access_audit")
                        .getSingleResult()).longValue());
    }

    private String auditColumn(String column) {
        return QuarkusTransaction.requiringNew()
                .call(() -> String.valueOf(entityManager
                        .createNativeQuery("select " + column + " from support_access_audit")
                        .getSingleResult()));
    }
}
