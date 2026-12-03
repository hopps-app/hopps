package app.hopps.verband;

import app.hopps.audit.domain.AuditEntityType;
import app.hopps.audit.domain.AuditLog;
import app.hopps.bommel.domain.Bommel;
import app.hopps.member.domain.Member;
import app.hopps.member.domain.MemberOrganization;
import app.hopps.member.domain.MemberStatus;
import app.hopps.member.domain.Role;
import app.hopps.member.repository.MemberRepository;
import app.hopps.organization.domain.Organization;
import app.hopps.organization.repository.OrganizationRepository;
import app.hopps.organization.service.KeycloakIdentityProvisioningService;
import app.hopps.organization.service.MembershipNotifier;
import app.hopps.shared.bootstrap.TestdataBootstrapper;
import app.hopps.shared.security.RequestedOrganization;
import app.hopps.verband.domain.Verband;
import app.hopps.verband.domain.VerbandManager;
import app.hopps.verband.repository.VerbandManagerRepository;
import app.hopps.verband.repository.VerbandRepository;
import io.quarkus.mailer.Mail;
import io.quarkus.mailer.MockMailbox;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.mockito.InjectSpy;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.keycloak.admin.client.Keycloak;
import org.keycloak.admin.client.resource.UsersResource;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static io.restassured.http.ContentType.JSON;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * The API for association managers ({@code /verbaende}): the overview, organizations and sub-associations they create,
 * and the managers they appoint and remove. Appointing follows the rules of inviting into an organization: an existing
 * account is reused and told by a notice, and the answer does not tell the two apart.
 * <p>
 * Fixture: association "landesverband-test" (V) with the sub-association "bezirk-test" (U). kaeltekrieger (X) belongs
 * to U; buehnefrei-ev and gruenes-herz-ev belong to no association. Mara (M) manages V and is a member nowhere.
 * Herlind, the owner of kaeltekrieger in the testdata, became its admin when it joined the association.
 */
@QuarkusTest
@TestSecurity(user = VerbandResourceTests.MARA_EMAIL)
@OidcSecurity(claims = @Claim(key = "sub", value = VerbandResourceTests.MARA_SUB))
class VerbandResourceTests {

    static final String MARA_EMAIL = "mara.manager@example.test";
    static final String MARA_SUB = "00000000-0000-0000-0000-000000000901";
    static final String ANNEKATHRIN_EMAIL = "annekathrinfeldhoff@inter-mail.none";
    static final String ANNEKATHRIN_SUB = "00000000-0000-0000-0000-000000000010";
    static final String ALICE_EMAIL = "alice@example.test";
    static final String ALICE_SUB = "eb4123a3-b722-4798-9af5-8957f823657a";

    private static final String BOB_EMAIL = "bob@example.test";
    private static final String NEW_EMAIL = "neue-managerin@example.test";

    private static final String LANDESVERBAND = "landesverband-test";
    private static final String BEZIRK = "bezirk-test";
    private static final String KAELTEKRIEGER = "kaeltekrieger";
    private static final String BUEHNEFREI = "buehnefrei-ev";

    @Inject
    Flyway flyway;

    @Inject
    TestdataBootstrapper testdataBootstrapper;

    @Inject
    OrganizationRepository organizationRepository;

    @Inject
    MemberRepository memberRepository;

    /** A spy, so a test can tell that no appointment was written; it works like the repository otherwise. */
    @InjectSpy
    VerbandRepository verbandRepository;

    @Inject
    VerbandManagerRepository verbandManagerRepository;

    @Inject
    MockMailbox mailbox;

    @Inject
    Keycloak keycloak;

    @Inject
    @ConfigProperty(name = "app.hopps.org.auth.realm-name")
    String realmName;

    @InjectSpy
    KeycloakIdentityProvisioningService identityProvisioning;

    @InjectSpy
    MembershipNotifier membershipNotifier;

    private long mara;
    private long annekathrin;
    private long landesverband;

    @BeforeEach
    void setUp() {
        flyway.clean();
        flyway.migrate();
        testdataBootstrapper.loadTestdata();
        mailbox.clear();
        removeIdentityProviderAccounts();

        QuarkusTransaction.requiringNew().run(() -> {
            Verband landesverbandEntity = new Verband("Landesverband Test", LANDESVERBAND, null);
            verbandRepository.persist(landesverbandEntity);
            Verband bezirk = new Verband("Bezirk Test", BEZIRK, landesverbandEntity);
            verbandRepository.persist(bezirk);

            Organization kaeltekrieger = organizationRepository.findBySlug(KAELTEKRIEGER);
            kaeltekrieger.setVerband(bezirk);
            memberRepository.findByEmail("h1978@company.none").changeRole(kaeltekrieger, Role.ADMIN);

            Member maraMember = new Member();
            maraMember.setEmail(MARA_EMAIL);
            maraMember.setFirstName("Mara");
            maraMember.setLastName("Manager");
            maraMember.setKeycloakId(MARA_SUB);
            maraMember.setStatus(MemberStatus.ACTIVE);
            memberRepository.persist(maraMember);
            verbandManagerRepository.persist(new VerbandManager(landesverbandEntity, maraMember));

            mara = maraMember.id;
            annekathrin = memberRepository.findByEmail(ANNEKATHRIN_EMAIL).id;
            landesverband = landesverbandEntity.id;
        });
    }

    /** Leaves the identity provider shared with the other test classes as it was. */
    @AfterEach
    void removeIdentityProviderAccounts() {
        UsersResource users = keycloak.realm(realmName).users();
        for (String email : List.of(NEW_EMAIL, BOB_EMAIL)) {
            users.searchByEmail(email, true).forEach(user -> users.delete(user.getId()).close());
        }
    }

    // --- overview -----------------------------------------------------------------------------------------------

    @Test
    @DisplayName("lists every association a manager manages, also those below their own")
    void listsMyAssociations() {
        given().get("/verbaende/mine")
                .then()
                .statusCode(200)
                .body("slug", contains(BEZIRK, LANDESVERBAND))
                .body("[0].name", is("Bezirk Test"))
                .body("[0].parentSlug", is(LANDESVERBAND))
                .body("[1].parentSlug", nullValue());
    }

    @Test
    @DisplayName("shows an association with its parent, sub-associations and organizations with their admins")
    void showsTheOverview() {
        given().get("/verbaende/" + LANDESVERBAND)
                .then()
                .statusCode(200)
                .body("slug", is(LANDESVERBAND))
                .body("name", is("Landesverband Test"))
                .body("parent", nullValue())
                .body("unterverbaende.slug", contains(BEZIRK))
                .body("vereine", empty())
                .body("canManage", is(true));

        given().get("/verbaende/" + BEZIRK)
                .then()
                .statusCode(200)
                .body("parent.slug", is(LANDESVERBAND))
                .body("parent.name", is("Landesverband Test"))
                .body("unterverbaende", empty())
                .body("vereine.slug", contains(KAELTEKRIEGER))
                .body("vereine[0].name", is("Eishockeyclub Kältekrieger e.V."))
                .body("vereine[0].admins", contains("Herlind Kutscher"));
    }

    @Test
    @TestSecurity(user = ANNEKATHRIN_EMAIL)
    @OidcSecurity(claims = @Claim(key = "sub", value = ANNEKATHRIN_SUB))
    @DisplayName("answers 404 to anyone who does not manage the association, like an unknown one")
    void outsidersGetNotFound() {
        given().get("/verbaende/mine").then().statusCode(200).body("$", empty());
        given().get("/verbaende/" + BEZIRK).then().statusCode(404);
        given().get("/verbaende/gibt-es-nicht").then().statusCode(404);
        given().get("/verbaende/" + BEZIRK + "/managers").then().statusCode(404);
        given().contentType(JSON)
                .body("{\"name\":\"Neu e.V.\",\"slug\":\"neu-ev\",\"type\":\"EINGETRAGENER_VEREIN\"}")
                .post("/verbaende/" + BEZIRK + "/vereine")
                .then()
                .statusCode(404);
        given().contentType(JSON)
                .body("{\"name\":\"Neu\",\"slug\":\"neu\"}")
                .post("/verbaende/" + BEZIRK + "/unterverbaende")
                .then()
                .statusCode(404);
        given().contentType(JSON)
                .body(appointment(NEW_EMAIL))
                .post("/verbaende/" + BEZIRK + "/managers")
                .then()
                .statusCode(404);
        given().delete("/verbaende/" + BEZIRK + "/managers/" + mara).then().statusCode(404);
        assertNull(QuarkusTransaction.requiringNew().call(() -> organizationRepository.findBySlug("neu-ev")));
    }

    @Test
    @TestSecurity(user = ANNEKATHRIN_EMAIL)
    @OidcSecurity(claims = @Claim(key = "sub", value = ANNEKATHRIN_SUB))
    @DisplayName("a manager of a sub-association does not reach the association above it")
    void subAssociationManagerDoesNotReachUp() {
        appoint(BEZIRK, annekathrin, MemberStatus.ACTIVE);

        given().get("/verbaende/mine")
                .then()
                .statusCode(200)
                .body("slug", contains(BEZIRK))
                .body("[0].parentSlug", nullValue());
        // The parent is not theirs to see: no link up, which would lead to a page that is not found.
        given().get("/verbaende/" + BEZIRK).then().statusCode(200).body("parent", nullValue());
        given().get("/verbaende/" + LANDESVERBAND).then().statusCode(404);
        given().get("/verbaende/" + LANDESVERBAND + "/managers").then().statusCode(404);
    }

    // --- organizations and sub-associations -------------------------------------------------------------------

    @Test
    @DisplayName("creates an organization below the association, with a root bommel and without members")
    void createsAnOrganization() {
        given().contentType(JSON)
                .body("{\"name\":\"KG Nord e.V.\",\"slug\":\"kg-nord\",\"type\":\"EINGETRAGENER_VEREIN\",\"country\":\"DE\"}")
                .post("/verbaende/" + LANDESVERBAND + "/vereine")
                .then()
                .statusCode(201)
                .body("slug", is("kg-nord"))
                .body("name", is("KG Nord e.V."))
                .body("admins", empty());

        QuarkusTransaction.requiringNew().run(() -> {
            Organization created = organizationRepository.findBySlug("kg-nord");
            assertNotNull(created);
            assertEquals(landesverband, created.getVerband().getId());
            Bommel root = created.getRootBommel();
            assertNotNull(root);
            assertEquals("KG Nord e.V.", root.getName());
            assertNull(root.getResponsibleMember());
            assertEquals(0L, MemberOrganization.count("organization.id", created.getId()));
            assertTrue(memberRepository.findById(mara).getMemberships().isEmpty());
        });

        // The manager acts there as its owner without being a member.
        given().get(RequestedOrganization.PREFIX + "kg-nord/organization/my/permissions")
                .then()
                .statusCode(200)
                .body("$", containsInAnyOrder(Role.OWNER.getPermissions().stream().map(Enum::name).toArray()));
        given().get("/verbaende/" + LANDESVERBAND)
                .then()
                .statusCode(200)
                .body("vereine.slug", contains("kg-nord"));
    }

    @Test
    @DisplayName("refuses a taken slug for an organization with 409, like registering one")
    void refusesATakenOrganizationSlug() {
        given().contentType(JSON)
                .body("{\"name\":\"Doppelt\",\"slug\":\"" + BUEHNEFREI + "\",\"type\":\"EINGETRAGENER_VEREIN\"}")
                .post("/verbaende/" + LANDESVERBAND + "/vereine")
                .then()
                .statusCode(409)
                .body("conflictingFields", contains("slug"));
        given().contentType(JSON)
                .body("{\"name\":\"\",\"slug\":\"Kein Slug\",\"type\":\"EINGETRAGENER_VEREIN\"}")
                .post("/verbaende/" + LANDESVERBAND + "/vereine")
                .then()
                .statusCode(400);
    }

    @Test
    @DisplayName("creates a sub-association, which the manager then manages too")
    void createsASubAssociation() {
        given().contentType(JSON)
                .body("{\"name\":\"Bezirk Süd\",\"slug\":\"bezirk-sued\"}")
                .post("/verbaende/" + BEZIRK + "/unterverbaende")
                .then()
                .statusCode(201)
                .body("slug", is("bezirk-sued"))
                .body("name", is("Bezirk Süd"));

        QuarkusTransaction.requiringNew().run(() -> {
            Verband created = verbandRepository.findBySlug("bezirk-sued");
            assertEquals(BEZIRK, created.getParent().getSlug());
            // Nobody was appointed: the managers above manage it.
            assertEquals(0L, verbandManagerRepository.count("verband.id", created.getId()));
        });
        given().get("/verbaende/mine")
                .then()
                .statusCode(200)
                .body("find { it.slug == 'bezirk-sued' }.parentSlug", is(BEZIRK));
        given().get("/verbaende/" + BEZIRK).then().statusCode(200).body("unterverbaende.slug", contains("bezirk-sued"));

        given().contentType(JSON)
                .body("{\"name\":\"Nochmal\",\"slug\":\"bezirk-sued\"}")
                .post("/verbaende/" + BEZIRK + "/unterverbaende")
                .then()
                .statusCode(409)
                .body("conflictingFields", contains("slug"));
        given().contentType(JSON)
                .body("{\"name\":\"Falsch\",\"slug\":\"Kein Slug\"}")
                .post("/verbaende/" + BEZIRK + "/unterverbaende")
                .then()
                .statusCode(400);
    }

    @Test
    @DisplayName("refuses the reserved slug mine and overlong names for a sub-association")
    void refusesReservedSlugsAndOverlongNames() {
        given().contentType(JSON)
                .body("{\"name\":\"Meins\",\"slug\":\"mine\"}")
                .post("/verbaende/" + BEZIRK + "/unterverbaende")
                .then()
                .statusCode(400);
        given().contentType(JSON)
                .body("{\"name\":\"" + "x".repeat(256) + "\",\"slug\":\"zu-lang\"}")
                .post("/verbaende/" + BEZIRK + "/unterverbaende")
                .then()
                .statusCode(400);

        QuarkusTransaction.requiringNew().run(() -> {
            assertNull(verbandRepository.findBySlug("mine"));
            assertNull(verbandRepository.findBySlug("zu-lang"));
        });
        // The own list stays reachable.
        given().get("/verbaende/mine").then().statusCode(200).body("slug", contains(BEZIRK, LANDESVERBAND));
    }

    // --- managers ------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("lists the managers of an association")
    void listsTheManagers() {
        given().get("/verbaende/" + LANDESVERBAND + "/managers")
                .then()
                .statusCode(200)
                .body("id", contains((int) mara))
                .body("[0].firstName", is("Mara"))
                .body("[0].lastName", is("Manager"))
                .body("[0].email", is(MARA_EMAIL))
                .body("[0].status", is("ACTIVE"));
        given().get("/verbaende/" + BEZIRK + "/managers").then().statusCode(200).body("$", empty());
    }

    @Test
    @DisplayName("appoints a person from an organization, keeps their account and tells them by email")
    void appointsAnExistingAccount() {
        given().contentType(JSON)
                .body(appointment(BOB_EMAIL))
                .post("/verbaende/" + LANDESVERBAND + "/managers")
                .then()
                .statusCode(201)
                .body("email", is(BOB_EMAIL))
                .body("firstName", is("Robert"))
                .body("lastName", is("Baumeister"))
                .body("status", is("INVITED"));

        verify(identityProvisioning, never()).inviteMember(any(), anyString());
        QuarkusTransaction.requiringNew().run(() -> {
            Member bob = memberRepository.findByEmail(BOB_EMAIL);
            assertEquals("Bob", bob.getFirstName());
            assertEquals(Role.ADMIN, bob.getRole(organizationRepository.findBySlug(BUEHNEFREI)).orElseThrow());
            VerbandManager appointment = verbandManagerRepository
                    .find("verband.id = ?1 and member.id = ?2", landesverband, bob.id)
                    .firstResult();
            assertEquals(MemberStatus.INVITED, appointment.getStatus());
            assertEquals("Robert", appointment.getInvitedFirstName());
            assertFalse(appointment.isCreatedByInvitation());
        });

        // The list shows the invitation, not the account.
        given().get("/verbaende/" + LANDESVERBAND + "/managers")
                .then()
                .statusCode(200)
                .body("find { it.email == '" + BOB_EMAIL + "' }.firstName", is("Robert"))
                .body("find { it.email == '" + BOB_EMAIL + "' }.status", is("INVITED"));

        List<Mail> mails = mailbox.getMailsSentTo(BOB_EMAIL);
        assertEquals(1, mails.size());
        Mail mail = mails.get(0);
        assertTrue(mail.getSubject().contains("Landesverband Test"), mail.getSubject());
        String text = mail.getText();
        assertTrue(
                text.contains("Mit dem bestehenden Zugang besteht jetzt Zugriff auf den Verband „Landesverband Test“ "
                        + "als Verbandsmanagement, eingeladen von Mara Manager.\n"),
                text);
        assertTrue(text.contains("Your existing login now gives access to the association \"Landesverband Test\" "
                + "as association management, invited by Mara Manager.\n"), text);
        assertTrue(text.contains("Verbandsmanagement"), text);
        assertTrue(text.contains("association management"), text);
        assertTrue(text.contains("Mara Manager"), text);
        assertTrue(text.indexOf("Verbandsmanagement") < text.indexOf("association management"), text);
        assertFalse(text.contains(MARA_EMAIL), text);
    }

    @Test
    @DisplayName("appoints a new address with a new account and the identity provider's invitation")
    void appointsANewAddress() {
        given().contentType(JSON)
                .body(appointment("Neue-Managerin@Example.TEST"))
                .post("/verbaende/" + LANDESVERBAND + "/managers")
                .then()
                .statusCode(201)
                .body("email", is(NEW_EMAIL))
                .body("firstName", is("Robert"))
                // Dev Services' Keycloak has no mail server.
                .body("status", is("INVITATION_FAILED"));

        verify(identityProvisioning).inviteMember(argThat(member -> NEW_EMAIL.equals(member.getEmail())),
                anyString());
        verify(membershipNotifier, never()).notifyAppointedManager(any(), any(), any());
        QuarkusTransaction.requiringNew().run(() -> {
            Member created = memberRepository.findByEmail(NEW_EMAIL);
            assertTrue(created.getMemberships().isEmpty());
            VerbandManager appointment = verbandManagerRepository.find("member.id", created.id).firstResult();
            assertEquals(landesverband, appointment.getVerband().getId());
            assertTrue(appointment.isCreatedByInvitation());
            assertEquals(MemberStatus.INVITATION_FAILED, appointment.getStatus());
        });
    }

    @Test
    @DisplayName("answers the same for an existing account and a new address")
    void sameAnswerForExistingAndNewAddresses() {
        doReturn(false).when(membershipNotifier).notifyAppointedManager(any(), any(), any());

        Map<String, Object> existing = withoutIdAndEmail(appoint("Bob@Example.TEST"));
        Map<String, Object> fresh = withoutIdAndEmail(appoint("Neue-Managerin@Example.TEST"));

        assertEquals(fresh, existing);
        assertEquals("INVITATION_FAILED", existing.get("status"));
    }

    @Test
    @DisplayName("sends the set-password invitation again to a person who never logged in, instead of the notice")
    void reinvitesAPersonWhoNeverLoggedIn() {
        QuarkusTransaction.requiringNew()
                .run(() -> memberRepository.update("status = ?1 where email = ?2", MemberStatus.INVITED, BOB_EMAIL));

        appoint(BOB_EMAIL);

        verify(identityProvisioning).inviteMember(argThat(member -> BOB_EMAIL.equals(member.getEmail())),
                anyString());
        verify(membershipNotifier, never()).notifyAppointedManager(any(), any(), any());
    }

    @Test
    @DisplayName("refuses to appoint a manager of the association again with 409 ALREADY_MANAGER")
    void refusesAnExistingManager() {
        given().contentType(JSON)
                .body("{\"firstName\":\"Mara\",\"lastName\":\"Manager\",\"email\":\"Mara.Manager@example.test\"}")
                .post("/verbaende/" + LANDESVERBAND + "/managers")
                .then()
                .statusCode(409)
                .body("code", is("ALREADY_MANAGER"));
        assertTrue(mailbox.getMailsSentTo(MARA_EMAIL).isEmpty());
    }

    @Test
    @DisplayName("refuses an appointment without a valid name and address")
    void refusesAnInvalidAppointment() {
        given().contentType(JSON)
                .body("{\"firstName\":\"\",\"lastName\":\"Baumeister\",\"email\":\"keine-adresse\"}")
                .post("/verbaende/" + LANDESVERBAND + "/managers")
                .then()
                .statusCode(400);
    }

    @Test
    @DisplayName("the last manager of an association stays, also when they want to leave")
    void lastManagerStays() {
        given().delete("/verbaende/" + LANDESVERBAND + "/managers/" + mara)
                .then()
                .statusCode(409)
                .body("code", is("LAST_MANAGER"));
        assertEquals(1L, QuarkusTransaction.requiringNew()
                .call(() -> verbandManagerRepository.count("verband.id", landesverband)));
    }

    @Test
    @DisplayName("a manager can leave as long as another one stays")
    void managerLeaves() {
        appoint(LANDESVERBAND, annekathrin, MemberStatus.ACTIVE);

        given().delete("/verbaende/" + LANDESVERBAND + "/managers/" + mara).then().statusCode(204);

        // Mara had no membership and manages nothing any more, so she is gone.
        assertNull(QuarkusTransaction.requiringNew().call(() -> memberRepository.findById(mara)));
    }

    @Test
    @DisplayName("removing a manager who is a member somewhere keeps the person")
    void removingAManagerKeepsAMember() {
        appoint(LANDESVERBAND, annekathrin, MemberStatus.ACTIVE);

        given().delete("/verbaende/" + LANDESVERBAND + "/managers/" + annekathrin).then().statusCode(204);

        QuarkusTransaction.requiringNew().run(() -> {
            Member member = memberRepository.findById(annekathrin);
            assertNotNull(member);
            assertEquals(1, member.getMemberships().size());
            assertEquals(0L, verbandManagerRepository.count("member.id", annekathrin));
        });
        given().get("/verbaende/" + LANDESVERBAND + "/managers")
                .then()
                .statusCode(200)
                .body("id", contains((int) mara));
    }

    @Test
    @DisplayName("the only manager of a sub-association can go, as the managers above still manage it")
    void subAssociationKeepsTheManagersAbove() {
        appoint(BEZIRK, annekathrin, MemberStatus.ACTIVE);

        given().delete("/verbaende/" + BEZIRK + "/managers/" + annekathrin).then().statusCode(204);
        given().delete("/verbaende/" + BEZIRK + "/managers/" + mara).then().statusCode(404);
    }

    @Test
    @TestSecurity(user = ANNEKATHRIN_EMAIL)
    @OidcSecurity(claims = @Claim(key = "sub", value = ANNEKATHRIN_SUB))
    @DisplayName("the appointment turns active once the manager works in an organization below the association")
    void appointmentTurnsActiveInAnOrganization() {
        appoint(LANDESVERBAND, annekathrin, MemberStatus.INVITED);

        given().get(RequestedOrganization.PREFIX + KAELTEKRIEGER + "/organization/my").then().statusCode(200);

        assertEquals(MemberStatus.ACTIVE, appointmentStatus(LANDESVERBAND, annekathrin));
    }

    @Test
    @TestSecurity(user = ANNEKATHRIN_EMAIL)
    @OidcSecurity(claims = @Claim(key = "sub", value = ANNEKATHRIN_SUB))
    @DisplayName("the appointment turns active once the manager opens the association")
    void appointmentTurnsActiveInTheOverview() {
        appoint(LANDESVERBAND, annekathrin, MemberStatus.INVITED);

        given().get("/verbaende/" + BEZIRK).then().statusCode(200);

        assertEquals(MemberStatus.ACTIVE, appointmentStatus(LANDESVERBAND, annekathrin));
    }

    @Test
    @TestSecurity(user = ANNEKATHRIN_EMAIL)
    @OidcSecurity(claims = @Claim(key = "sub", value = ANNEKATHRIN_SUB))
    @DisplayName("working in an organization takes up no pending appointment outside its chain of associations")
    void appointmentOutsideTheChainStaysPending() {
        QuarkusTransaction.requiringNew().run(() -> {
            Verband suedbezirk = new Verband("Bezirk Süd", "bezirk-sued", verbandRepository.findBySlug(LANDESVERBAND));
            verbandRepository.persist(suedbezirk);
        });
        appoint(LANDESVERBAND, annekathrin, MemberStatus.ACTIVE);
        appoint("bezirk-sued", annekathrin, MemberStatus.INVITED);

        // Kältekrieger belongs to bezirk-test, which she reaches; her pending appointment is for a sibling.
        given().get(RequestedOrganization.PREFIX + KAELTEKRIEGER + "/organization/my").then().statusCode(200);

        verify(verbandRepository, never()).markAppointmentsActive(anyLong(), anyLong());
        assertEquals(MemberStatus.INVITED, appointmentStatus("bezirk-sued", annekathrin));
    }

    // --- transparency ---------------------------------------------------------------------------------------------

    @Test
    @TestSecurity(user = ANNEKATHRIN_EMAIL)
    @OidcSecurity(claims = @Claim(key = "sub", value = ANNEKATHRIN_SUB))
    @DisplayName("members of an organization of an association see who reaches it through the association")
    void membersSeeTheAssociationAccess() {
        given().get(RequestedOrganization.PREFIX + KAELTEKRIEGER + "/organization/my/verband-access")
                .then()
                .statusCode(200)
                .body("verband.slug", is(BEZIRK))
                .body("verband.name", is("Bezirk Test"))
                .body("managers", contains("Mara Manager"));
    }

    @Test
    @DisplayName("a manager appointed at two levels is named once, by the active appointment")
    void namesAManagerOnceByTheActiveAppointment() {
        QuarkusTransaction.requiringNew().run(() -> {
            VerbandManager pending = new VerbandManager(verbandRepository.findBySlug(LANDESVERBAND),
                    memberRepository.findById(annekathrin));
            pending.setStatus(MemberStatus.INVITED);
            pending.setInvitedFirstName("Anne");
            pending.setInvitedLastName("Eingeladen");
            verbandManagerRepository.persist(pending);
        });
        appoint(BEZIRK, annekathrin, MemberStatus.ACTIVE);

        given().get(RequestedOrganization.PREFIX + KAELTEKRIEGER + "/organization/my/verband-access")
                .then()
                .statusCode(200)
                .body("managers", contains("Annekathrin Feldhof", "Mara Manager"));
    }

    @Test
    @TestSecurity(user = ALICE_EMAIL)
    @OidcSecurity(claims = @Claim(key = "sub", value = ALICE_SUB))
    @DisplayName("an organization without an association names none")
    void noAssociationNoAccess() {
        given().get("/organization/my/verband-access")
                .then()
                .statusCode(200)
                .body("verband", nullValue())
                .body("managers", empty());
    }

    @Test
    @DisplayName("audits changes of a manager without membership with the association they act through")
    void auditsTheAssociation() {
        createTransaction();
        AuditLog entry = latestTransactionAudit();
        assertEquals(mara, entry.actorMemberId);
        assertEquals(landesverband, entry.viaVerbandId);
    }

    @Test
    @TestSecurity(user = ANNEKATHRIN_EMAIL)
    @OidcSecurity(claims = @Claim(key = "sub", value = ANNEKATHRIN_SUB))
    @DisplayName("audits changes of a member without an association, even if they manage it too")
    void auditsMembersWithoutAssociation() {
        appoint(LANDESVERBAND, annekathrin, MemberStatus.ACTIVE);

        createTransaction();
        AuditLog entry = latestTransactionAudit();
        assertEquals(annekathrin, entry.actorMemberId);
        assertNull(entry.viaVerbandId);
    }

    private void createTransaction() {
        given().contentType(JSON)
                .body("{\"name\":\"Über den Verband\",\"total\":12.50,\"privatelyPaid\":false}")
                .post(RequestedOrganization.PREFIX + KAELTEKRIEGER + "/transactions")
                .then()
                .statusCode(201);
    }

    private AuditLog latestTransactionAudit() {
        return QuarkusTransaction.requiringNew()
                .call(() -> AuditLog.<AuditLog> find("entityType = ?1 order by id desc", AuditEntityType.TRANSACTION)
                        .firstResult());
    }

    // --- helpers ---------------------------------------------------------------------------------------------------

    private static String appointment(String email) {
        return "{\"firstName\":\"Robert\",\"lastName\":\"Baumeister\",\"email\":\"" + email + "\"}";
    }

    private Map<String, Object> appoint(String email) {
        return given().contentType(JSON)
                .body(appointment(email))
                .post("/verbaende/" + LANDESVERBAND + "/managers")
                .then()
                .statusCode(201)
                .extract()
                .as(Map.class);
    }

    private static Map<String, Object> withoutIdAndEmail(Map<String, Object> answer) {
        Map<String, Object> copy = new HashMap<>(answer);
        copy.remove("id");
        copy.remove("email");
        return copy;
    }

    private void appoint(String verbandSlug, long memberId, MemberStatus status) {
        QuarkusTransaction.requiringNew().run(() -> {
            VerbandManager appointment = new VerbandManager(verbandRepository.findBySlug(verbandSlug),
                    memberRepository.findById(memberId));
            appointment.setStatus(status);
            verbandManagerRepository.persist(appointment);
        });
    }

    private MemberStatus appointmentStatus(String verbandSlug, long memberId) {
        return QuarkusTransaction.requiringNew()
                .call(() -> verbandManagerRepository.find("verband.slug = ?1 and member.id = ?2", verbandSlug, memberId)
                        .firstResult()
                        .getStatus());
    }
}
