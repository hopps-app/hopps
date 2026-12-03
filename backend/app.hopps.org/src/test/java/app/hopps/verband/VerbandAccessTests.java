package app.hopps.verband;

import app.hopps.member.domain.Member;
import app.hopps.member.domain.MemberOrganization;
import app.hopps.member.domain.MemberStatus;
import app.hopps.member.domain.Role;
import app.hopps.member.repository.MemberRepository;
import app.hopps.organization.domain.Organization;
import app.hopps.organization.repository.OrganizationRepository;
import app.hopps.shared.bootstrap.TestdataBootstrapper;
import app.hopps.shared.security.NoOrganizationAccessException;
import app.hopps.shared.security.OrganizationNotAccessibleException;
import app.hopps.shared.security.RequestedOrganization;
import app.hopps.verband.domain.Verband;
import app.hopps.verband.domain.VerbandManager;
import app.hopps.verband.repository.VerbandManagerRepository;
import app.hopps.verband.repository.VerbandRepository;
import app.hopps.verband.service.VerbandAccess;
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
import java.util.Set;

import static io.restassured.RestAssured.given;
import static io.restassured.http.ContentType.JSON;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Association managers act as owners in every organization below their association, without being members there.
 * <p>
 * Fixture: association "landesverband-test" (V) with the sub-association "bezirk-test" (U). kaeltekrieger (X) belongs
 * to U; buehnefrei-ev (Y) and gruenes-herz-ev belong to no association. Mara (M) manages V and is a member nowhere.
 * Herlind, the owner of kaeltekrieger in the testdata, became an admin when it joined the association, as there are no
 * owners in an organization of an association.
 */
@QuarkusTest
@TestSecurity(user = VerbandAccessTests.MARA_EMAIL)
@OidcSecurity(claims = @Claim(key = "sub", value = VerbandAccessTests.MARA_SUB))
class VerbandAccessTests {

    static final String MARA_EMAIL = "mara.manager@example.test";
    static final String MARA_SUB = "00000000-0000-0000-0000-000000000901";
    static final String HERLIND_EMAIL = "h1978@company.none";
    static final String HERLIND_SUB = "00000000-0000-0000-0000-000000000009";
    static final String ANNEKATHRIN_EMAIL = "annekathrinfeldhoff@inter-mail.none";
    static final String ANNEKATHRIN_SUB = "00000000-0000-0000-0000-000000000010";

    private static final String LANDESVERBAND = "landesverband-test";
    private static final String BEZIRK = "bezirk-test";
    private static final String KAELTEKRIEGER = "kaeltekrieger";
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

    @Inject
    VerbandRepository verbandRepository;

    @Inject
    VerbandManagerRepository verbandManagerRepository;

    @Inject
    VerbandAccess verbandAccess;

    private long mara;
    private long herlind;
    private long annekathrin;

    @BeforeEach
    void setUp() {
        flyway.clean();
        flyway.migrate();
        testdataBootstrapper.loadTestdata();

        QuarkusTransaction.requiringNew().run(() -> {
            Verband landesverband = new Verband("Landesverband Test", LANDESVERBAND, null);
            verbandRepository.persist(landesverband);
            Verband bezirk = new Verband("Bezirk Test", BEZIRK, landesverband);
            verbandRepository.persist(bezirk);

            Organization kaeltekrieger = organizationRepository.findBySlug(KAELTEKRIEGER);
            kaeltekrieger.setVerband(bezirk);
            Member herlindMember = memberRepository.findByEmail(HERLIND_EMAIL);
            herlindMember.changeRole(kaeltekrieger, Role.ADMIN);

            Member maraMember = new Member();
            maraMember.setEmail(MARA_EMAIL);
            maraMember.setFirstName("Mara");
            maraMember.setLastName("Manager");
            maraMember.setKeycloakId(MARA_SUB);
            maraMember.setStatus(MemberStatus.ACTIVE);
            memberRepository.persist(maraMember);
            verbandManagerRepository.persist(new VerbandManager(landesverband, maraMember));

            mara = maraMember.id;
            herlind = herlindMember.id;
            annekathrin = memberRepository.findByEmail(ANNEKATHRIN_EMAIL).id;
        });
    }

    @Test
    @DisplayName("a manager acts as an owner in an organization below a sub-association")
    void managerActsAsOwnerBelowTheAssociation() {
        given().get(prefixed(KAELTEKRIEGER, "/organization/my"))
                .then()
                .statusCode(200)
                .body("slug", is(KAELTEKRIEGER))
                .body("$", not(hasKey("verband")));

        given().get(prefixed(KAELTEKRIEGER, "/organization/my/permissions"))
                .then()
                .statusCode(200)
                .body("$", containsInAnyOrder(Role.OWNER.getPermissions()
                        .stream()
                        .map(Enum::name)
                        .toArray()));

        given().contentType(JSON)
                .body("{\"name\":\"Umbenannt\",\"slug\":\"kaeltekrieger\",\"type\":\"EINGETRAGENER_VEREIN\"}")
                .put(prefixed(KAELTEKRIEGER, "/organization/my"))
                .then()
                .statusCode(200);
        assertEquals("Umbenannt", QuarkusTransaction.requiringNew()
                .call(() -> organizationRepository.findBySlug(KAELTEKRIEGER).getName()));
    }

    @Test
    @DisplayName("a manager reaches no organization outside the association, by slug or path prefix")
    void organizationsOutsideAreNotAccessible() {
        given().get(prefixed(BUEHNEFREI, "/organization/my"))
                .then()
                .statusCode(403)
                .body("code", is(OrganizationNotAccessibleException.CODE));
        given().get(prefixed(GRUENES_HERZ, "/organization/my"))
                .then()
                .statusCode(403)
                .body("code", is(OrganizationNotAccessibleException.CODE));

        given().get("/organization/" + BUEHNEFREI)
                .then()
                .statusCode(404);
        given().get("/organization/" + KAELTEKRIEGER)
                .then()
                .statusCode(200);
    }

    @Test
    @DisplayName("my organizations list an organization reached through the association without a role")
    void myOrganizationsNameTheAssociation() {
        given().get(prefixed(KAELTEKRIEGER, "/member/me/organizations"))
                .then()
                .statusCode(200)
                .body("slug", contains(KAELTEKRIEGER))
                .body("[0].role", nullValue())
                .body("[0].viaVerband", is(BEZIRK))
                .body("[0].current", is(true));
    }

    @Test
    @DisplayName("a manager without any membership lists the organizations below the association, none of them current")
    void managerWithoutMembershipListsTheirOrganizations() {
        given().get("/member/me/organizations")
                .then()
                .statusCode(200)
                .body("slug", contains(KAELTEKRIEGER))
                .body("[0].role", nullValue())
                .body("[0].viaVerband", is(BEZIRK))
                .body("[0].current", is(false));
    }

    @Test
    @DisplayName("without a membership, a request without prefix has no organization until one is selected")
    void managerWithoutMembershipSelectsAnOrganization() {
        given().get("/organization/my")
                .then()
                .statusCode(403)
                .body("code", is(NoOrganizationAccessException.CODE));

        given().contentType(JSON)
                .body("{\"slug\":\"" + KAELTEKRIEGER + "\"}")
                .put("/member/me/current-organization")
                .then()
                .statusCode(204);

        given().get("/organization/my")
                .then()
                .statusCode(200)
                .body("slug", is(KAELTEKRIEGER));
    }

    @Test
    @DisplayName("a manager who is also a viewer of an organization outside the association only views there")
    void ownMembershipOutsideKeepsItsRole() {
        QuarkusTransaction.requiringNew()
                .run(() -> memberRepository.findById(mara)
                        .addOrganization(organizationRepository.findBySlug(BUEHNEFREI), Role.VIEWER));

        given().get(prefixed(BUEHNEFREI, "/organization/my/permissions"))
                .then()
                .statusCode(200)
                .body("$", contains("VIEW_BOOKKEEPING"));
        given().contentType(JSON)
                .body("{\"name\":\"Umbenannt\",\"slug\":\"buehnefrei-ev\",\"type\":\"EINGETRAGENER_VEREIN\"}")
                .put(prefixed(BUEHNEFREI, "/organization/my"))
                .then()
                .statusCode(403);

        given().get(prefixed(KAELTEKRIEGER, "/organization/my/permissions"))
                .then()
                .statusCode(200)
                .body("$", hasItems("MANAGE_ORGANIZATION", "MANAGE_OWNERS"));

        // Sorted by name: "Kältekrieger e.V." before "Theatervereine Bühnefrei e.V.".
        given().get(prefixed(BUEHNEFREI, "/member/me/organizations"))
                .then()
                .statusCode(200)
                .body("slug", contains(KAELTEKRIEGER, BUEHNEFREI))
                .body("[0].role", nullValue())
                .body("[0].viaVerband", is(BEZIRK))
                .body("[1].role", is("VIEWER"))
                .body("[1].viaVerband", nullValue());
    }

    @Test
    @TestSecurity(user = HERLIND_EMAIL)
    @OidcSecurity(claims = @Claim(key = "sub", value = HERLIND_SUB))
    @DisplayName("an admin cannot make anyone an owner in an organization of an association")
    void ownerRoleCannotBeGivenByAnAdmin() {
        given().contentType(JSON)
                .body("{\"firstName\":\"Olga\",\"lastName\":\"Owner\",\"email\":\"olga.owner@example.test\",\"role\":\"OWNER\"}")
                .post(prefixed(KAELTEKRIEGER, "/organization/my/members"))
                .then()
                .statusCode(400);

        given().contentType(JSON)
                .body("{\"role\":\"OWNER\"}")
                .put(prefixed(KAELTEKRIEGER, "/organization/my/members/" + annekathrin + "/role"))
                .then()
                .statusCode(400);

        QuarkusTransaction.requiringNew()
                .run(() -> assertEquals(Role.TREASURER, memberRepository.findById(annekathrin)
                        .getRole(organizationRepository.findBySlug(KAELTEKRIEGER))
                        .orElseThrow()));
        assertNull(QuarkusTransaction.requiringNew()
                .call(() -> memberRepository.findByEmail("olga.owner@example.test")));
    }

    @Test
    @DisplayName("not even a manager can make anyone an owner in an organization of an association")
    void ownerRoleCannotBeGivenByAManager() {
        given().contentType(JSON)
                .body("{\"role\":\"OWNER\"}")
                .put(prefixed(KAELTEKRIEGER, "/organization/my/members/" + annekathrin + "/role"))
                .then()
                .statusCode(400);
    }

    @Test
    @DisplayName("an organization of an association has no owner, and its last admin can be removed")
    void lastAdminCanBeRemoved() {
        assertEquals(0L, QuarkusTransaction.requiringNew()
                .call(() -> MemberOrganization.count("organization.slug = ?1 and role = ?2", KAELTEKRIEGER,
                        Role.OWNER)));

        given().delete(prefixed(KAELTEKRIEGER, "/organization/my/members/" + herlind))
                .then()
                .statusCode(204);

        // kaeltekrieger was her only organization, so she is gone entirely.
        assertNull(QuarkusTransaction.requiringNew().call(() -> memberRepository.findById(herlind)));
    }

    @Test
    @TestSecurity(user = ANNEKATHRIN_EMAIL)
    @OidcSecurity(claims = @Claim(key = "sub", value = ANNEKATHRIN_SUB))
    @DisplayName("an owner left over in an organization of an association can leave, as the association keeps it")
    void leftoverOwnerCanLeave() {
        QuarkusTransaction.requiringNew()
                .run(() -> memberRepository.findById(annekathrin)
                        .changeRole(organizationRepository.findBySlug(KAELTEKRIEGER), Role.OWNER));

        given().delete("/member/me/organizations/" + KAELTEKRIEGER)
                .then()
                .statusCode(204);
    }

    @Test
    @TestSecurity(user = ANNEKATHRIN_EMAIL)
    @OidcSecurity(claims = @Claim(key = "sub", value = ANNEKATHRIN_SUB))
    @DisplayName("a manager who leaves their last organization stays in hopps and keeps working through the association")
    void managerLeavingTheirLastOrganizationStays() {
        QuarkusTransaction.requiringNew()
                .run(() -> verbandManagerRepository.persist(new VerbandManager(
                        verbandRepository.findBySlug(LANDESVERBAND), memberRepository.findById(annekathrin))));

        given().delete("/member/me/organizations/" + KAELTEKRIEGER)
                .then()
                .statusCode(204);

        QuarkusTransaction.requiringNew().run(() -> {
            Member member = memberRepository.findById(annekathrin);
            assertNotNull(member);
            assertTrue(member.getMemberships().isEmpty());
        });
        given().get(prefixed(KAELTEKRIEGER, "/organization/my"))
                .then()
                .statusCode(200);
    }

    @Test
    @DisplayName("a manager of a sub-association reaches only what is below it")
    void subAssociationManagerReachesOnlyBelow() {
        QuarkusTransaction.requiringNew().run(() -> {
            Verband landesverband = verbandRepository.findBySlug(LANDESVERBAND);
            Verband bezirk = verbandRepository.findBySlug(BEZIRK);
            organizationRepository.findBySlug(GRUENES_HERZ).setVerband(landesverband);
            verbandManagerRepository.persist(new VerbandManager(bezirk, memberRepository.findById(annekathrin)));
        });

        QuarkusTransaction.requiringNew().run(() -> {
            Verband landesverband = verbandRepository.findBySlug(LANDESVERBAND);
            Verband bezirk = verbandRepository.findBySlug(BEZIRK);
            Member maraMember = memberRepository.findById(mara);
            Member annekathrinMember = memberRepository.findById(annekathrin);
            Organization kaeltekrieger = organizationRepository.findBySlug(KAELTEKRIEGER);
            Organization gruenesHerz = organizationRepository.findBySlug(GRUENES_HERZ);
            Organization buehnefrei = organizationRepository.findBySlug(BUEHNEFREI);

            assertEquals(Set.of(landesverband.id, bezirk.id), verbandAccess.managedVerbandIds(maraMember));
            assertEquals(Set.of(bezirk.id), verbandAccess.managedVerbandIds(annekathrinMember));

            assertTrue(verbandAccess.managesVerband(maraMember, bezirk));
            assertTrue(verbandAccess.managesVerband(annekathrinMember, bezirk));
            assertFalse(verbandAccess.managesVerband(annekathrinMember, landesverband));

            assertTrue(verbandAccess.managesOrganization(maraMember, gruenesHerz));
            assertTrue(verbandAccess.managesOrganization(maraMember, kaeltekrieger));
            assertTrue(verbandAccess.managesOrganization(annekathrinMember, kaeltekrieger));
            assertFalse(verbandAccess.managesOrganization(annekathrinMember, gruenesHerz));
            assertFalse(verbandAccess.managesOrganization(maraMember, buehnefrei));
        });
    }

    @Test
    @DisplayName("a deleted association grants nothing, neither itself nor below it")
    void deletedAssociationGrantsNothing() {
        QuarkusTransaction.requiringNew()
                .run(() -> verbandRepository.findBySlug(LANDESVERBAND).setDeletedAt(Instant.now()));

        QuarkusTransaction.requiringNew()
                .run(() -> assertTrue(verbandAccess.managedVerbandIds(memberRepository.findById(mara)).isEmpty()));
        given().get(prefixed(KAELTEKRIEGER, "/organization/my"))
                .then()
                .statusCode(403)
                .body("code", is(OrganizationNotAccessibleException.CODE));
    }

    private static String prefixed(String slug, String path) {
        return RequestedOrganization.PREFIX + slug + path;
    }
}
