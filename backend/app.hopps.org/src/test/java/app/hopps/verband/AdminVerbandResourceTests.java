package app.hopps.verband;

import app.hopps.member.domain.Member;
import app.hopps.member.domain.MemberOrganization;
import app.hopps.member.domain.MemberStatus;
import app.hopps.member.domain.Role;
import app.hopps.member.repository.MemberRepository;
import app.hopps.organization.domain.Organization;
import app.hopps.organization.repository.OrganizationRepository;
import app.hopps.organization.service.PersistMemberDelegate;
import app.hopps.shared.bootstrap.TestdataBootstrapper;
import app.hopps.verband.domain.Verband;
import app.hopps.verband.domain.VerbandManager;
import app.hopps.verband.repository.VerbandManagerRepository;
import app.hopps.verband.repository.VerbandRepository;
import io.quarkus.mailer.Mail;
import io.quarkus.mailer.MockMailbox;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import jakarta.inject.Inject;
import jakarta.ws.rs.BadRequestException;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.keycloak.admin.client.Keycloak;
import org.keycloak.admin.client.resource.UsersResource;

import java.util.List;

import static io.restassured.RestAssured.given;
import static io.restassured.http.ContentType.JSON;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The platform admin's API for associations ({@code /admin/verbaende}): creating and moving associations, appointing
 * their first managers, and attaching and detaching organizations. The platform admin has no hopps account of their
 * own. Single-tenant mode hides the API, see {@code SingleTenantOrganizationResourceTest}.
 * <p>
 * Test data: kaeltekrieger (id 3) is owned by Herlind (member 9), gruenes-herz-ev (id 2) by Emanuel (member 2); no
 * organization belongs to an association.
 */
@QuarkusTest
@TestSecurity(user = AdminVerbandResourceTests.ADMIN_EMAIL, roles = "admin")
class AdminVerbandResourceTests {

    static final String ADMIN_EMAIL = "admin@example.test";

    private static final String PATH = "/admin/verbaende";
    private static final String NEW_EMAIL = "erste-managerin@example.test";
    private static final String BOB_EMAIL = "bob@example.test";

    private static final String LANDESVERBAND = "landesverband-test";
    private static final String BEZIRK = "bezirk-test";

    private static final long GRUENES_HERZ = 2;
    private static final long KAELTEKRIEGER = 3;
    private static final long EMANUEL = 2;
    private static final long HERLIND = 9;
    private static final long ANNEKATHRIN = 10;
    private static final long ALICE = 21;
    private static final long BOB = 23;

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
    PersistMemberDelegate persistMemberDelegate;

    @Inject
    MockMailbox mailbox;

    @Inject
    Keycloak keycloak;

    @Inject
    @ConfigProperty(name = "app.hopps.org.auth.realm-name")
    String realmName;

    @BeforeEach
    void setUp() {
        flyway.clean();
        flyway.migrate();
        testdataBootstrapper.loadTestdata();
        mailbox.clear();
        removeIdentityProviderAccounts();
    }

    /** Leaves the identity provider shared with the other test classes as it was. */
    @AfterEach
    void removeIdentityProviderAccounts() {
        UsersResource users = keycloak.realm(realmName).users();
        for (String email : List.of(NEW_EMAIL, BOB_EMAIL)) {
            users.searchByEmail(email, true).forEach(user -> users.delete(user.getId()).close());
        }
    }

    // --- access ---------------------------------------------------------------------------------------------------

    @Test
    @TestSecurity(user = "alice@example.test", roles = "user")
    @DisplayName("is for the platform admin only")
    void rejectsEveryoneElse() {
        given().get(PATH).then().statusCode(403);
        given().contentType(JSON)
                .body(association("Landesverband", "landesverband", null))
                .post(PATH)
                .then()
                .statusCode(403);
        given().get(PATH + "/" + LANDESVERBAND).then().statusCode(403);
        given().contentType(JSON).body("{\"name\":\"Neu\"}").put(PATH + "/" + LANDESVERBAND).then().statusCode(403);
        given().contentType(JSON)
                .body(appointment(NEW_EMAIL))
                .post(PATH + "/" + LANDESVERBAND + "/managers")
                .then()
                .statusCode(403);
        given().delete(PATH + "/" + LANDESVERBAND + "/managers/" + ALICE).then().statusCode(403);
        given().post(PATH + "/" + LANDESVERBAND + "/organizations/" + KAELTEKRIEGER).then().statusCode(403);
        given().queryParam("newOwnerMemberId", HERLIND)
                .delete(PATH + "/" + LANDESVERBAND + "/organizations/" + KAELTEKRIEGER)
                .then()
                .statusCode(403);
    }

    @Test
    @DisplayName("lists no association with the test data, whose sample association is for dev mode only")
    void noAssociationsInTheTestData() {
        given().get(PATH).then().statusCode(200).body("$", empty());
    }

    // --- creating and moving --------------------------------------------------------------------------------------

    @Test
    @DisplayName("creates top-level associations and sub-associations and lists them by name")
    void createsAssociations() {
        given().contentType(JSON)
                .body(association("Landesverband Test", LANDESVERBAND, null))
                .post(PATH)
                .then()
                .statusCode(201)
                .body("slug", is(LANDESVERBAND))
                .body("name", is("Landesverband Test"))
                .body("parent", nullValue());
        given().contentType(JSON)
                .body(association("Bezirk Test", BEZIRK, LANDESVERBAND))
                .post(PATH)
                .then()
                .statusCode(201)
                .body("slug", is(BEZIRK))
                .body("parent.slug", is(LANDESVERBAND));

        given().get(PATH)
                .then()
                .statusCode(200)
                .body("slug", contains(BEZIRK, LANDESVERBAND))
                .body("[0].parentSlug", is(LANDESVERBAND))
                .body("[1].parentSlug", nullValue())
                .body("[1].organizationCount", is(0))
                .body("[1].managerCount", is(0))
                .body("[1].createdAt", notNullValue());
        given().get(PATH + "/" + LANDESVERBAND)
                .then()
                .statusCode(200)
                .body("name", is("Landesverband Test"))
                .body("parent", nullValue())
                .body("unterverbaende.slug", contains(BEZIRK))
                .body("managers", empty())
                .body("organizations", empty());
        given().get(PATH + "/" + BEZIRK).then().statusCode(200).body("parent.name", is("Landesverband Test"));
        given().get(PATH + "/unbekannt").then().statusCode(404);
    }

    @Test
    @DisplayName("refuses an association with an unknown parent, a taken, invalid or reserved slug, or no name")
    void refusesInvalidAssociations() {
        createAssociation("Landesverband Test", LANDESVERBAND, null);

        given().contentType(JSON).body(association("Bezirk", BEZIRK, "unbekannt")).post(PATH).then().statusCode(400);
        given().contentType(JSON)
                .body(association("Doppelt", LANDESVERBAND, null))
                .post(PATH)
                .then()
                .statusCode(409)
                .body("conflictingFields", contains("slug"));
        given().contentType(JSON).body(association("Falsch", "Kein Slug", null)).post(PATH).then().statusCode(400);
        given().contentType(JSON).body(association("Meins", "mine", null)).post(PATH).then().statusCode(400);
        given().contentType(JSON).body(association(" ", "ohne-name", null)).post(PATH).then().statusCode(400);
        given().contentType(JSON).post(PATH).then().statusCode(400);

        assertEquals(1L, QuarkusTransaction.requiringNew().call(() -> verbandRepository.count()));
    }

    @Test
    @DisplayName("moves and renames an association, but never below itself or one of its sub-associations")
    void movesWithoutCycles() {
        createAssociation("Landesverband Test", LANDESVERBAND, null);
        createAssociation("Bezirk Test", BEZIRK, LANDESVERBAND);
        createAssociation("Ortsgruppe Test", "ortsgruppe-test", BEZIRK);

        given().contentType(JSON)
                .body(move("Landesverband Test", LANDESVERBAND))
                .put(PATH + "/" + LANDESVERBAND)
                .then()
                .statusCode(400);
        given().contentType(JSON)
                .body(move("Landesverband Test", BEZIRK))
                .put(PATH + "/" + LANDESVERBAND)
                .then()
                .statusCode(400);
        given().contentType(JSON)
                .body(move("Landesverband Test", "ortsgruppe-test"))
                .put(PATH + "/" + LANDESVERBAND)
                .then()
                .statusCode(400);
        given().contentType(JSON)
                .body(move("Landesverband Test", "unbekannt"))
                .put(PATH + "/" + LANDESVERBAND)
                .then()
                .statusCode(400);
        given().contentType(JSON).body(move("", null)).put(PATH + "/" + LANDESVERBAND).then().statusCode(400);
        given().contentType(JSON).body(move("Neu", null)).put(PATH + "/unbekannt").then().statusCode(404);
        assertNull(parentSlugOf(LANDESVERBAND));
        assertEquals(BEZIRK, parentSlugOf("ortsgruppe-test"));

        // The local group moves up next to the district, under a new name.
        given().contentType(JSON)
                .body(move("Ortsgruppe Neu", LANDESVERBAND))
                .put(PATH + "/ortsgruppe-test")
                .then()
                .statusCode(200)
                .body("name", is("Ortsgruppe Neu"))
                .body("parent.slug", is(LANDESVERBAND));
        assertEquals(LANDESVERBAND, parentSlugOf("ortsgruppe-test"));

        // And the district becomes an association of its own.
        given().contentType(JSON)
                .body(move("Bezirk Test", null))
                .put(PATH + "/" + BEZIRK)
                .then()
                .statusCode(200)
                .body("parent", nullValue());
        assertNull(parentSlugOf(BEZIRK));
    }

    // --- managers ---------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("appoints the first manager of an association like a manager does, without being a member")
    void appointsTheFirstManager() {
        createAssociation("Landesverband Test", LANDESVERBAND, null);

        given().contentType(JSON)
                .body(appointment(NEW_EMAIL))
                .post(PATH + "/" + LANDESVERBAND + "/managers")
                .then()
                .statusCode(201)
                .body("email", is(NEW_EMAIL))
                .body("firstName", is("Robert"))
                // Dev Services' Keycloak has no mail server.
                .body("status", is("INVITATION_FAILED"));

        given().get(PATH + "/" + LANDESVERBAND)
                .then()
                .statusCode(200)
                .body("managers.email", contains(NEW_EMAIL));
        given().get(PATH).then().statusCode(200).body("[0].managerCount", is(1));

        given().contentType(JSON)
                .body(appointment(NEW_EMAIL))
                .post(PATH + "/" + LANDESVERBAND + "/managers")
                .then()
                .statusCode(409)
                .body("code", is("ALREADY_MANAGER"));
        given().contentType(JSON)
                .body(appointment(NEW_EMAIL))
                .post(PATH + "/unbekannt/managers")
                .then()
                .statusCode(404);
    }

    @Test
    @DisplayName("appoints a person with an account and tells them by email, without naming the platform admin")
    void appointsAnExistingAccount() {
        createAssociation("Landesverband Test", LANDESVERBAND, null);

        given().contentType(JSON)
                .body(appointment(BOB_EMAIL))
                .post(PATH + "/" + LANDESVERBAND + "/managers")
                .then()
                .statusCode(201)
                .body("email", is(BOB_EMAIL))
                .body("firstName", is("Robert"))
                .body("status", is("INVITED"));

        List<Mail> mails = mailbox.getMailsSentTo(BOB_EMAIL);
        assertEquals(1, mails.size());
        String text = mails.get(0).getText();
        assertTrue(text.contains("„Landesverband Test“ als Verbandsmanagement.\n"), text);
        assertFalse(text.contains("eingeladen von"), text);
    }

    @Test
    @DisplayName("may remove the last manager of an association")
    void removesTheLastManager() {
        createAssociation("Landesverband Test", LANDESVERBAND, null);
        QuarkusTransaction.requiringNew()
                .run(() -> verbandManagerRepository.persist(
                        new VerbandManager(verbandRepository.findBySlug(LANDESVERBAND),
                                memberRepository.findById(ALICE))));

        given().delete(PATH + "/" + LANDESVERBAND + "/managers/" + ANNEKATHRIN).then().statusCode(404);
        given().delete(PATH + "/" + LANDESVERBAND + "/managers/" + ALICE).then().statusCode(204);

        QuarkusTransaction.requiringNew().run(() -> {
            assertEquals(0L, verbandManagerRepository.count());
            // Alice keeps her membership, and so her account.
            assertTrue(memberRepository.findByIdOptional(ALICE).isPresent());
        });
    }

    // --- organizations ----------------------------------------------------------------------------------------------

    @Test
    @DisplayName("attaches an organization, whose owners become admins")
    void attachesAnOrganization() {
        createAssociation("Landesverband Test", LANDESVERBAND, null);

        given().post(PATH + "/" + LANDESVERBAND + "/organizations/" + KAELTEKRIEGER).then().statusCode(204);

        assertEquals(LANDESVERBAND, verbandSlugOf(KAELTEKRIEGER));
        assertEquals(Role.ADMIN, roleOf(HERLIND, KAELTEKRIEGER));
        assertEquals(Role.TREASURER, roleOf(ANNEKATHRIN, KAELTEKRIEGER));
        // Other organizations stay as they are.
        assertEquals(Role.OWNER, roleOf(EMANUEL, GRUENES_HERZ));

        given().get(PATH + "/" + LANDESVERBAND)
                .then()
                .statusCode(200)
                .body("organizations.id", contains((int) KAELTEKRIEGER))
                .body("organizations.slug", contains("kaeltekrieger"));
        given().get(PATH).then().statusCode(200).body("[0].organizationCount", is(1));
        given().get("/admin/organizations")
                .then()
                .statusCode(200)
                .body("find { it.slug == 'kaeltekrieger' }.verbandSlug", is(LANDESVERBAND))
                .body("find { it.slug == 'gruenes-herz-ev' }.verbandSlug", nullValue());
    }

    @Test
    @DisplayName("refuses an organization that belongs to another association, and unknown ones")
    void refusesAnOrganizationOfAnotherAssociation() {
        createAssociation("Landesverband Test", LANDESVERBAND, null);
        createAssociation("Anderer Verband", "anderer-verband", null);
        given().post(PATH + "/" + LANDESVERBAND + "/organizations/" + KAELTEKRIEGER).then().statusCode(204);

        given().post(PATH + "/anderer-verband/organizations/" + KAELTEKRIEGER)
                .then()
                .statusCode(409)
                .body("code", is("ALREADY_IN_VERBAND"));
        // Attaching it again where it is changes nothing.
        given().post(PATH + "/" + LANDESVERBAND + "/organizations/" + KAELTEKRIEGER).then().statusCode(204);
        given().post(PATH + "/" + LANDESVERBAND + "/organizations/999").then().statusCode(404);
        given().post(PATH + "/unbekannt/organizations/" + GRUENES_HERZ).then().statusCode(404);

        assertEquals(LANDESVERBAND, verbandSlugOf(KAELTEKRIEGER));
        assertNull(verbandSlugOf(GRUENES_HERZ));
    }

    @Test
    @DisplayName("an owner cannot slip in from a request that read the organization before it was attached")
    void noOwnerAfterAttaching() {
        Organization before = QuarkusTransaction.requiringNew()
                .call(() -> organizationRepository.findById(KAELTEKRIEGER));
        createAssociation("Landesverband Test", LANDESVERBAND, null);
        given().post(PATH + "/" + LANDESVERBAND + "/organizations/" + KAELTEKRIEGER).then().statusCode(204);

        Member newPerson = new Member();
        newPerson.setEmail("spaete-besitzerin@example.test");
        newPerson.setFirstName("Späte");
        newPerson.setLastName("Besitzerin");
        newPerson.setStatus(MemberStatus.INVITED);
        assertThrows(BadRequestException.class,
                () -> persistMemberDelegate.persistMember(newPerson, before, Role.OWNER, false));
        assertThrows(BadRequestException.class,
                () -> persistMemberDelegate.addMembership(ALICE, "alice@example.test", before, Role.OWNER, "Alice",
                        "Musterfrau", MemberStatus.INVITED, null, false));

        assertNull(QuarkusTransaction.requiringNew()
                .call(() -> memberRepository.findByEmail("spaete-besitzerin@example.test")));
        assertNull(roleOf(ALICE, KAELTEKRIEGER));
    }

    @Test
    @DisplayName("detaches an organization, and a member of the platform admin's choice becomes its owner")
    void detachesAnOrganization() {
        createAssociation("Landesverband Test", LANDESVERBAND, null);
        createAssociation("Anderer Verband", "anderer-verband", null);
        given().post(PATH + "/" + LANDESVERBAND + "/organizations/" + KAELTEKRIEGER).then().statusCode(204);
        String organization = PATH + "/" + LANDESVERBAND + "/organizations/" + KAELTEKRIEGER;

        given().delete(organization).then().statusCode(400);
        // Alice is no member of kaeltekrieger.
        given().queryParam("newOwnerMemberId", ALICE).delete(organization).then().statusCode(400);
        given().queryParam("newOwnerMemberId", 999).delete(organization).then().statusCode(400);
        given().queryParam("newOwnerMemberId", ANNEKATHRIN)
                .delete(PATH + "/anderer-verband/organizations/" + KAELTEKRIEGER)
                .then()
                .statusCode(404);
        assertEquals(LANDESVERBAND, verbandSlugOf(KAELTEKRIEGER));

        given().queryParam("newOwnerMemberId", ANNEKATHRIN).delete(organization).then().statusCode(204);

        assertNull(verbandSlugOf(KAELTEKRIEGER));
        assertEquals(Role.OWNER, roleOf(ANNEKATHRIN, KAELTEKRIEGER));
        assertEquals(Role.ADMIN, roleOf(HERLIND, KAELTEKRIEGER));
        given().get(PATH + "/" + LANDESVERBAND).then().statusCode(200).body("organizations", empty());
        given().queryParam("newOwnerMemberId", ANNEKATHRIN).delete(organization).then().statusCode(404);
    }

    @Test
    @DisplayName("only an active member can become the owner of an organization that leaves its association")
    void detachRefusesAPendingMember() {
        createAssociation("Landesverband Test", LANDESVERBAND, null);
        given().post(PATH + "/" + LANDESVERBAND + "/organizations/" + KAELTEKRIEGER).then().statusCode(204);
        // Alice is invited into kaeltekrieger but never worked there; Bob's invitation could not be emailed.
        addMembership(ALICE, KAELTEKRIEGER, Role.VIEWER, MemberStatus.INVITED);
        addMembership(BOB, KAELTEKRIEGER, Role.VIEWER, MemberStatus.INVITATION_FAILED);
        String organization = PATH + "/" + LANDESVERBAND + "/organizations/" + KAELTEKRIEGER;

        // Only the active members are offered.
        given().get(PATH + "/" + LANDESVERBAND)
                .then()
                .statusCode(200)
                .body("organizations[0].ownerCandidates.id", hasItem((int) ANNEKATHRIN))
                .body("organizations[0].ownerCandidates.id", not(hasItem((int) ALICE)))
                .body("organizations[0].ownerCandidates.id", not(hasItem((int) BOB)));

        for (long pending : List.of(ALICE, BOB)) {
            given().queryParam("newOwnerMemberId", pending)
                    .delete(organization)
                    .then()
                    .statusCode(400)
                    .body("code", is("OWNER_NOT_ACTIVE"));
        }

        assertEquals(LANDESVERBAND, verbandSlugOf(KAELTEKRIEGER));
        assertEquals(Role.VIEWER, roleOf(ALICE, KAELTEKRIEGER));
        assertEquals(Role.VIEWER, roleOf(BOB, KAELTEKRIEGER));
        assertEquals(Role.ADMIN, roleOf(HERLIND, KAELTEKRIEGER));

        given().queryParam("newOwnerMemberId", ANNEKATHRIN).delete(organization).then().statusCode(204);
        assertEquals(Role.OWNER, roleOf(ANNEKATHRIN, KAELTEKRIEGER));
    }

    @Test
    @DisplayName("attaching turns a pending owner invitation into an admin invitation too")
    void attachDemotesAPendingOwner() {
        createAssociation("Landesverband Test", LANDESVERBAND, null);
        addMembership(ALICE, GRUENES_HERZ, Role.OWNER, MemberStatus.INVITED);

        given().post(PATH + "/" + LANDESVERBAND + "/organizations/" + GRUENES_HERZ).then().statusCode(204);

        assertEquals(Role.ADMIN, roleOf(ALICE, GRUENES_HERZ));
        assertEquals(Role.ADMIN, roleOf(EMANUEL, GRUENES_HERZ));
        assertEquals(MemberStatus.INVITED, QuarkusTransaction.requiringNew()
                .call(() -> MemberOrganization
                        .<MemberOrganization> find("member.id = ?1 and organization.id = ?2", ALICE, GRUENES_HERZ)
                        .firstResult()
                        .getStatus()));
    }

    // --- helpers ----------------------------------------------------------------------------------------------------

    private static String association(String name, String slug, String parentSlug) {
        return "{\"name\":\"" + name + "\",\"slug\":\"" + slug + "\""
                + (parentSlug == null ? "" : ",\"parentSlug\":\"" + parentSlug + "\"") + "}";
    }

    private static String move(String name, String parentSlug) {
        return "{\"name\":\"" + name + "\"" + (parentSlug == null ? "" : ",\"parentSlug\":\"" + parentSlug + "\"")
                + "}";
    }

    private static String appointment(String email) {
        return "{\"firstName\":\"Robert\",\"lastName\":\"Baumeister\",\"email\":\"" + email + "\"}";
    }

    private void createAssociation(String name, String slug, String parentSlug) {
        QuarkusTransaction.requiringNew()
                .run(() -> verbandRepository.persist(new Verband(name, slug,
                        parentSlug == null ? null : verbandRepository.findBySlug(parentSlug))));
    }

    private String parentSlugOf(String slug) {
        return QuarkusTransaction.requiringNew().call(() -> {
            Verband parent = verbandRepository.findBySlug(slug).getParent();
            return parent == null ? null : parent.getSlug();
        });
    }

    private String verbandSlugOf(long organizationId) {
        return QuarkusTransaction.requiringNew().call(() -> {
            Verband verband = organizationRepository.findById(organizationId).getVerband();
            return verband == null ? null : verband.getSlug();
        });
    }

    private void addMembership(long memberId, long organizationId, Role role, MemberStatus status) {
        QuarkusTransaction.requiringNew().run(() -> {
            Member member = memberRepository.findById(memberId);
            MemberOrganization membership = member.addOrganization(organizationRepository.findById(organizationId),
                    role);
            membership.setStatus(status);
        });
    }

    private Role roleOf(long memberId, long organizationId) {
        return QuarkusTransaction.requiringNew()
                .call(() -> MemberOrganization
                        .<MemberOrganization> find("member.id = ?1 and organization.id = ?2", memberId, organizationId)
                        .firstResultOptional()
                        .map(MemberOrganization::getRole)
                        .orElse(null));
    }
}
