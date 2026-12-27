package app.hopps.shared.security;

import app.hopps.audit.domain.AuditEntityType;
import app.hopps.audit.domain.AuditLog;
import app.hopps.member.domain.Member;
import app.hopps.member.domain.MemberStatus;
import app.hopps.member.domain.Role;
import app.hopps.member.repository.MemberRepository;
import app.hopps.organization.repository.OrganizationRepository;
import app.hopps.shared.bootstrap.TestdataBootstrapper;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import jakarta.inject.Inject;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static io.restassured.RestAssured.given;
import static io.restassured.http.ContentType.JSON;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Platform admins (realm role {@code admin}) act as owners in every organization, without being members there, and what
 * they do is told apart from what members do.
 * <p>
 * Fixture: Petra, a platform admin with a member row but no membership. buehnefrei-ev and gruenes-herz-ev are
 * organizations of the testdata; Alice owns buehnefrei-ev.
 */
@QuarkusTest
@TestSecurity(user = PlatformAdminAccessTests.PETRA_EMAIL, roles = "admin")
@OidcSecurity(claims = @Claim(key = "sub", value = PlatformAdminAccessTests.PETRA_SUB))
class PlatformAdminAccessTests {

    static final String PETRA_EMAIL = "petra.plattform@example.test";
    static final String PETRA_SUB = "00000000-0000-0000-0000-0000000000ad";
    static final String ALICE_EMAIL = "alice@example.test";
    static final String ALICE_SUB = "eb4123a3-b722-4798-9af5-8957f823657a";

    private static final String BUEHNEFREI = "buehnefrei-ev";
    private static final String GRUENES_HERZ = "gruenes-herz-ev";

    @Inject
    Flyway flyway;

    @Inject
    TestdataBootstrapper testdataBootstrapper;

    @Inject
    OrganizationRepository organizationRepository;

    @Inject
    MemberRepository memberRepository;

    private long petra;

    @BeforeEach
    void setUp() {
        flyway.clean();
        flyway.migrate();
        testdataBootstrapper.loadTestdata();

        petra = QuarkusTransaction.requiringNew().call(() -> {
            Member member = new Member();
            member.setEmail(PETRA_EMAIL);
            member.setFirstName("Petra");
            member.setLastName("Plattform");
            member.setKeycloakId(PETRA_SUB);
            member.setStatus(MemberStatus.ACTIVE);
            memberRepository.persist(member);
            return member.id;
        });
    }

    @Test
    @DisplayName("a platform admin acts as an owner in any organization named in the request")
    void adminActsAsOwnerEverywhere() {
        for (String slug : new String[] { BUEHNEFREI, GRUENES_HERZ }) {
            given().get(prefixed(slug, "/organization/my"))
                    .then()
                    .statusCode(200)
                    .body("slug", is(slug));
            given().get(prefixed(slug, "/organization/my/permissions"))
                    .then()
                    .statusCode(200)
                    .body("$", containsInAnyOrder(Role.OWNER.getPermissions()
                            .stream()
                            .map(Enum::name)
                            .toArray()));
        }

        // An endpoint behind a permission check, and a change.
        given().get(prefixed(BUEHNEFREI, "/transactions"))
                .then()
                .statusCode(200);
        given().contentType(JSON)
                .body("{\"name\":\"Umbenannt\",\"slug\":\"buehnefrei-ev\",\"type\":\"EINGETRAGENER_VEREIN\"}")
                .put(prefixed(BUEHNEFREI, "/organization/my"))
                .then()
                .statusCode(200);
        assertEquals("Umbenannt", QuarkusTransaction.requiringNew()
                .call(() -> organizationRepository.findBySlug(BUEHNEFREI).getName()));
    }

    @Test
    @DisplayName("without an organization named in the request a platform admin has none")
    void adminHasNoDefaultOrganization() {
        given().get("/organization/my")
                .then()
                .statusCode(403)
                .body("code", is(NoOrganizationAccessException.CODE));
        given().get("/member/me/organizations")
                .then()
                .statusCode(200)
                .body("$", empty());
        given().get("/transactions")
                .then()
                .statusCode(403);
    }

    @Test
    @DisplayName("an unknown or deleted organization stays inaccessible")
    void unknownAndDeletedOrganizationsAreNotAccessible() {
        given().get(prefixed("gibt-es-nicht", "/organization/my"))
                .then()
                .statusCode(403)
                .body("code", is(OrganizationNotAccessibleException.CODE));

        QuarkusTransaction.requiringNew()
                .run(() -> organizationRepository.findBySlug(GRUENES_HERZ).setDeletedAt(Instant.now()));
        given().get(prefixed(GRUENES_HERZ, "/organization/my"))
                .then()
                .statusCode(403)
                .body("code", is(OrganizationNotAccessibleException.CODE));
        given().get(prefixed(GRUENES_HERZ, "/transactions"))
                .then()
                .statusCode(403);
    }

    @Test
    @TestSecurity(user = PETRA_EMAIL, roles = "user")
    @OidcSecurity(claims = @Claim(key = "sub", value = PETRA_SUB))
    @DisplayName("without the admin role the same account reaches nothing")
    void withoutTheRoleNothingIsGranted() {
        given().get(prefixed(BUEHNEFREI, "/organization/my"))
                .then()
                .statusCode(403)
                .body("code", is(OrganizationNotAccessibleException.CODE));
        given().get(prefixed(BUEHNEFREI, "/transactions"))
                .then()
                .statusCode(403);
    }

    @Test
    @DisplayName("the profile and the list of organizations mark support access, and list nothing else")
    void supportAccessIsMarked() {
        given().get(prefixed(BUEHNEFREI, "/member/me"))
                .then()
                .statusCode(200)
                .body("supportAccess", is(true))
                .body("role", nullValue());

        given().get(prefixed(BUEHNEFREI, "/member/me/organizations"))
                .then()
                .statusCode(200)
                .body("slug", contains(BUEHNEFREI))
                .body("[0].supportAccess", is(true))
                .body("[0].current", is(true))
                .body("[0].role", nullValue())
                .body("[0].viaVerband", nullValue());
    }

    @Test
    @DisplayName("an opened organization cannot become the admin's default")
    void supportOrganizationIsNoDefault() {
        given().contentType(JSON)
                .body("{\"slug\":\"" + BUEHNEFREI + "\"}")
                .put(prefixed(BUEHNEFREI, "/member/me/current-organization"))
                .then()
                .statusCode(403)
                .body("code", is(OrganizationNotAccessibleException.CODE));
    }

    @Test
    @DisplayName("a platform admin is no member: not listed, and not selectable as the responsible person")
    void adminIsNoMember() {
        given().get(prefixed(BUEHNEFREI, "/organization/" + BUEHNEFREI + "/members"))
                .then()
                .statusCode(200)
                .body("email", not(hasItem(PETRA_EMAIL)));

        long rootBommel = QuarkusTransaction.requiringNew()
                .call(() -> organizationRepository.findBySlug(BUEHNEFREI).getRootBommel().id);
        given().contentType(JSON)
                .body("{\"name\":\"Support\",\"emoji\":\"x\",\"parent\":{\"id\":" + rootBommel
                        + "},\"responsibleMember\":{\"id\":" + petra + "}}")
                .post(prefixed(BUEHNEFREI, "/bommel"))
                .then()
                .statusCode(400);
    }

    @Test
    @DisplayName("changes through support access are marked in the audit trail")
    void auditMarksSupportAccess() {
        createTransaction();

        AuditLog entry = latestTransactionAudit();
        assertEquals(petra, entry.actorMemberId);
        assertEquals("Petra Plattform", entry.actorName);
        assertTrue(entry.viaPlatformAdmin);
    }

    @Test
    @TestSecurity(user = ALICE_EMAIL, roles = "user")
    @OidcSecurity(claims = @Claim(key = "sub", value = ALICE_SUB))
    @DisplayName("a member's own work is not support access")
    void membersAreNotMarked() {
        given().get(prefixed(BUEHNEFREI, "/member/me"))
                .then()
                .statusCode(200)
                .body("supportAccess", is(false));
        given().get(prefixed(BUEHNEFREI, "/member/me/organizations"))
                .then()
                .statusCode(200)
                .body("supportAccess", not(hasItem(true)));

        createTransaction();
        assertFalse(latestTransactionAudit().viaPlatformAdmin);
    }

    @Test
    @DisplayName("an admin with a lower role of their own acts through support access, an owner does not")
    void ownRoleDecidesWhetherItIsSupportAccess() {
        addMembership(Role.VIEWER);
        given().get(prefixed(BUEHNEFREI, "/member/me"))
                .then()
                .statusCode(200)
                .body("supportAccess", is(true))
                .body("role", is("VIEWER"));
        given().get(prefixed(BUEHNEFREI, "/organization/my/permissions"))
                .then()
                .statusCode(200)
                .body("$", hasItem("MANAGE_ORGANIZATION"));

        QuarkusTransaction.requiringNew()
                .run(() -> memberRepository.findById(petra)
                        .changeRole(organizationRepository.findBySlug(BUEHNEFREI), Role.OWNER));
        given().get(prefixed(BUEHNEFREI, "/member/me"))
                .then()
                .statusCode(200)
                .body("supportAccess", is(false))
                .body("role", is("OWNER"));
        createTransaction();
        assertFalse(latestTransactionAudit().viaPlatformAdmin);
    }

    private void addMembership(Role role) {
        QuarkusTransaction.requiringNew()
                .run(() -> memberRepository.findById(petra)
                        .addOrganization(organizationRepository.findBySlug(BUEHNEFREI), role));
    }

    private void createTransaction() {
        given().contentType(JSON)
                .body("{\"name\":\"Vom Support\",\"total\":12.50,\"privatelyPaid\":false}")
                .post(prefixed(BUEHNEFREI, "/transactions"))
                .then()
                .statusCode(201);
    }

    private AuditLog latestTransactionAudit() {
        return QuarkusTransaction.requiringNew()
                .call(() -> AuditLog
                        .<AuditLog> find("entityType = ?1 order by occurredAt desc, id desc",
                                AuditEntityType.TRANSACTION)
                        .firstResult());
    }

    private static String prefixed(String slug, String path) {
        return RequestedOrganization.PREFIX + slug + path;
    }
}
