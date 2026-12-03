package app.hopps.organization;

import app.hopps.member.domain.Member;
import app.hopps.member.domain.MemberOrganization;
import app.hopps.member.domain.MemberStatus;
import app.hopps.member.domain.Role;
import app.hopps.member.repository.MemberRepository;
import app.hopps.organization.repository.OrganizationRepository;
import app.hopps.organization.service.KeycloakIdentityProvisioningService;
import app.hopps.organization.model.MemberUpdateInput;
import app.hopps.organization.service.MembershipNotifier;
import app.hopps.organization.service.OrganizationMemberService;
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
import io.quarkus.test.junit.mockito.InjectSpy;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.response.ExtractableResponse;
import io.restassured.response.Response;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.keycloak.admin.client.Keycloak;
import org.keycloak.admin.client.resource.UsersResource;
import org.keycloak.representations.idm.CredentialRepresentation;
import org.keycloak.representations.idm.UserRepresentation;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * Inviting a person who already has a hopps account, here Bob, a board member of buehnefrei-ev, invited into
 * gruenes-herz-ev by its owner Emanuel. The account is reused as it is, the membership exists right away, and hopps
 * itself tells Bob by email. The inviting owner gets the same answer as for an address nobody has used yet, so it does
 * not tell them that the account exists.
 */
@QuarkusTest
@TestSecurity(user = "emanuel_urban@domain.none")
@OidcSecurity(claims = @Claim(key = "sub", value = "00000000-0000-0000-0000-000000000002"))
class InviteExistingAccountTests {

    private static final String BOB_EMAIL = "bob@example.test";
    private static final String BOB_KEYCLOAK_ID = "00000000-0000-0000-0000-000000000023";
    private static final String NEW_EMAIL = "noch-kein-konto@example.test";
    /** An address of Emanuel's that has no hopps account, for him to try to take an invited person's account over. */
    private static final String EMANUEL_PRIVATE_EMAIL = "emanuel.privat@example.test";
    private static final String CORRECTED_EMAIL = "korrigiert@example.test";
    /** Addresses with a typo, invited first and then corrected. */
    private static final String TYPO_EMAIL = "tippfehler@example.test";
    private static final String OTHER_TYPO_EMAIL = "tippfehler-2@example.test";
    /** The token subject the person invited at {@link #NEW_EMAIL} logs in with, in the test that has them log in. */
    private static final String NEW_PERSON_SUB = "00000000-0000-0000-0000-000000000099";
    private static final String EMANUEL_EMAIL = "emanuel_urban@domain.none";
    private static final String GRUENES_HERZ = "gruenes-herz-ev";
    private static final String BUEHNEFREI = "buehnefrei-ev";
    /** "Fundraising & Spenden", a child of gruenes-herz-ev's root. */
    private static final long GRUENES_HERZ_CHILD_BOMMEL = 3;

    @Inject
    Flyway flyway;

    @Inject
    TestdataBootstrapper testdataBootstrapper;

    @Inject
    MemberRepository memberRepository;

    @Inject
    OrganizationRepository organizationRepository;

    @Inject
    MockMailbox mailbox;

    @Inject
    OrganizationMemberService organizationMemberService;

    @Inject
    PersistMemberDelegate persistMemberDelegate;

    @Inject
    Keycloak keycloak;

    @Inject
    @ConfigProperty(name = "app.hopps.org.auth.realm-name")
    String realmName;

    @Inject
    @ConfigProperty(name = "app.hopps.org.auth.invitation.redirect-uri")
    String spaUrl;

    @Inject
    VerbandRepository verbandRepository;

    @Inject
    VerbandManagerRepository verbandManagerRepository;

    @InjectSpy
    KeycloakIdentityProvisioningService identityProvisioning;

    @InjectSpy
    MembershipNotifier membershipNotifier;

    @BeforeEach
    void setUp() {
        flyway.clean();
        flyway.migrate();
        testdataBootstrapper.loadTestdata();
        mailbox.clear();
        removeIdentityProviderAccounts();
        // Something only the account knows, which the inviting owner must not get to see.
        QuarkusTransaction.requiringNew()
                .run(() -> memberRepository.update("phoneNumber = ?1, position = ?2 where email = ?3",
                        "+49 170 0000023", "Intendant", BOB_EMAIL));
    }

    /** Leaves the identity provider shared with the other test classes as it was. */
    @AfterEach
    void removeIdentityProviderAccounts() {
        UsersResource users = keycloak.realm(realmName).users();
        users.searchByEmail(NEW_EMAIL, true).forEach(user -> users.delete(user.getId()).close());
        users.searchByEmail(BOB_EMAIL, true).forEach(user -> users.delete(user.getId()).close());
        users.searchByEmail(EMANUEL_PRIVATE_EMAIL, true).forEach(user -> users.delete(user.getId()).close());
        users.searchByEmail(CORRECTED_EMAIL, true).forEach(user -> users.delete(user.getId()).close());
        users.searchByEmail(TYPO_EMAIL, true).forEach(user -> users.delete(user.getId()).close());
        users.searchByEmail(OTHER_TYPO_EMAIL, true).forEach(user -> users.delete(user.getId()).close());
    }

    @Test
    @DisplayName("adds a person from another organization, keeps their account and tells them by email")
    void invitesPersonFromAnotherOrganization() {
        given()
                .contentType(MediaType.APPLICATION_JSON)
                .body(invitation(BOB_EMAIL))
                .when()
                .post("/organization/my/members")
                .then()
                .statusCode(201)
                .body("email", is(BOB_EMAIL))
                .body("firstName", is("Robert"))
                .body("lastName", is("Baumeister"))
                .body("status", is("INVITED"))
                .body("role", is("TREASURER"))
                .body("phoneNumber", is(nullValue()))
                .body("position", is(nullValue()))
                .body("setupLink", is(nullValue()));

        // The account stays as it is: same identity, same name, the other organization untouched.
        verify(identityProvisioning, never()).inviteMember(any(), anyString());
        QuarkusTransaction.requiringNew().run(() -> {
            Member bob = memberRepository.findByEmail(BOB_EMAIL);
            assertEquals(BOB_KEYCLOAK_ID, bob.getKeycloakId());
            assertEquals("Bob", bob.getFirstName());
            assertEquals("Mustermann", bob.getLastName());
            assertEquals(MemberStatus.ACTIVE, bob.getStatus());

            MemberOrganization invited = bob.membershipIn(organizationRepository.findBySlug(GRUENES_HERZ))
                    .orElseThrow();
            assertEquals(Role.TREASURER, invited.getRole());
            assertEquals(MemberStatus.INVITED, invited.getStatus());
            assertEquals("Robert", invited.getInvitedFirstName());
            assertEquals("Baumeister", invited.getInvitedLastName());

            MemberOrganization own = bob.membershipIn(organizationRepository.findBySlug(BUEHNEFREI)).orElseThrow();
            assertEquals(Role.ADMIN, own.getRole());
        });

        // The member list shows the invitation, not the account.
        given()
                .when()
                .get("/organization/" + GRUENES_HERZ + "/members")
                .then()
                .statusCode(200)
                .body("find { it.email == '" + BOB_EMAIL + "' }.firstName", is("Robert"))
                .body("find { it.email == '" + BOB_EMAIL + "' }.status", is("INVITED"))
                .body("find { it.email == '" + BOB_EMAIL + "' }.phoneNumber", is(nullValue()));

        List<Mail> mails = mailbox.getMailsSentTo(BOB_EMAIL);
        assertEquals(1, mails.size());
        Mail mail = mails.get(0);
        assertTrue(mail.getSubject().contains("Grünes Herz e.V."), mail.getSubject());
        String text = mail.getText();
        assertTrue(text.contains("Grünes Herz e.V."), text);
        assertTrue(text.contains("Kassier:in"), text);
        assertTrue(text.contains("Treasurer"), text);
        assertTrue(text.contains("Emanuel Urban"), text);
        assertTrue(text.contains(spaUrl), text);
        // German first, English below.
        assertTrue(text.indexOf("Kassier:in") < text.indexOf("Treasurer"), text);
        // Only the inviter's name, nothing else about them.
        assertTrue(!text.contains("emanuel_urban@domain.none"), text);
    }

    @Test
    @DisplayName("answers the same for an existing account and a new address when the emails went out")
    void sameAnswerWhenTheEmailsWentOut() {
        // Dev Services' Keycloak has no mail server; pretend it sent the invitation like a configured one would.
        doAnswer(invocation -> {
            Object created = invocation.callRealMethod();
            invocation.<Member> getArgument(0).setStatus(MemberStatus.INVITED);
            return created;
        }).when(identityProvisioning).inviteMember(any(), anyString());

        Map<String, Object> existing = sameAnswerExceptId("Bob@Example.TEST", "Noch-Kein-Konto@Example.TEST");

        assertEquals("INVITED", existing.get("status"));
    }

    @Test
    @DisplayName("answers the same for an existing account and a new address when the emails failed")
    void sameAnswerWhenTheEmailsFailed() {
        // Dev Services' Keycloak has no mail server, so the invitation of a new address fails on its own.
        doReturn(false).when(membershipNotifier).notifyAddedToOrganization(any(), any(), any(), any());

        Map<String, Object> existing = sameAnswerExceptId("Bob@Example.TEST", "Noch-Kein-Konto@Example.TEST");

        assertEquals("INVITATION_FAILED", existing.get("status"));
    }

    @Test
    @DisplayName("shows a pending invitation's email as typed, also for an account stored with capitals")
    void showsThePendingEmailAsTypedForAnAccountStoredWithCapitals() {
        // Founders and older invitations kept the address as it was typed.
        QuarkusTransaction.requiringNew()
                .run(() -> memberRepository.update("email = ?1 where email = ?2", "Bob@Example.TEST", BOB_EMAIL));
        doReturn(false).when(membershipNotifier).notifyAddedToOrganization(any(), any(), any(), any());

        sameAnswerExceptId(BOB_EMAIL, NEW_EMAIL);

        given()
                .when()
                .get("/organization/" + GRUENES_HERZ + "/members")
                .then()
                .statusCode(200)
                .body("find { it.firstName == 'Robert' && it.email == '" + BOB_EMAIL + "' }", notNullValue())
                .body("find { it.email == 'Bob@Example.TEST' }", nullValue());
        // The account itself keeps its address.
        QuarkusTransaction.requiringNew()
                .run(() -> assertEquals("Bob@Example.TEST",
                        memberRepository.findByEmailIgnoreCase(BOB_EMAIL).getEmail()));
    }

    @Test
    @DisplayName("rejects inviting someone who is already a member of this organization")
    void rejectsAnExistingMember() {
        invite(BOB_EMAIL);
        mailbox.clear();

        given()
                .contentType(MediaType.APPLICATION_JSON)
                .body(invitation(BOB_EMAIL))
                .when()
                .post("/organization/my/members")
                .then()
                .statusCode(409)
                .body("code", is("ALREADY_MEMBER"))
                .body("message", is(org.hamcrest.Matchers.notNullValue()));

        assertTrue(mailbox.getMailsSentTo(BOB_EMAIL).isEmpty());
        // The other organization stays as it was.
        QuarkusTransaction.requiringNew().run(() -> {
            Member bob = memberRepository.findByEmail(BOB_EMAIL);
            assertEquals(2, bob.getMemberships().size());
            assertEquals(Role.ADMIN,
                    bob.getRole(organizationRepository.findBySlug(BUEHNEFREI)).orElseThrow());
        });
    }

    @Test
    @DisplayName("rejects inviting a member who joined the organization long ago")
    void rejectsAnActiveMember() {
        given()
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"firstName\": \"Emanuel\", \"lastName\": \"Urban\", \"email\": \"emanuel_urban@domain.none\"}")
                .when()
                .post("/organization/my/members")
                .then()
                .statusCode(409)
                .body("code", is("ALREADY_MEMBER"));
    }

    @Test
    @DisplayName("marks the membership as failed when the email cannot be sent")
    void marksMembershipFailedWhenTheEmailCannotBeSent() {
        doReturn(false).when(membershipNotifier).notifyAddedToOrganization(any(), any(), any(), any());

        given()
                .contentType(MediaType.APPLICATION_JSON)
                .body(invitation(BOB_EMAIL))
                .when()
                .post("/organization/my/members")
                .then()
                .statusCode(201)
                .body("status", is("INVITATION_FAILED"))
                .body("setupLink", is(nullValue()));

        QuarkusTransaction.requiringNew().run(() -> {
            Member bob = memberRepository.findByEmail(BOB_EMAIL);
            assertEquals(MemberStatus.INVITATION_FAILED,
                    bob.membershipIn(organizationRepository.findBySlug(GRUENES_HERZ)).orElseThrow().getStatus());
            // The account itself can still log in as before.
            assertEquals(MemberStatus.ACTIVE, bob.getStatus());
        });

        given()
                .when()
                .get("/organization/" + GRUENES_HERZ + "/members")
                .then()
                .statusCode(200)
                .body("find { it.email == '" + BOB_EMAIL + "' }.status", is("INVITATION_FAILED"));
    }

    @Test
    @DisplayName("sends the set-password invitation again to a person who never logged in, instead of the notice")
    void reinvitesAPersonWhoNeverLoggedIn() {
        // Bob was invited to buehnefrei-ev but has never logged in: an identity provider account without a password.
        // The test realm has no users of its own, so the account is made here and linked to Bob.
        UserRepresentation account = new UserRepresentation();
        account.setEmail(BOB_EMAIL);
        account.setUsername(BOB_EMAIL);
        account.setEnabled(true);
        UsersResource users = keycloak.realm(realmName).users();
        users.create(account).close();
        String accountId = users.searchByEmail(BOB_EMAIL, true).get(0).getId();
        QuarkusTransaction.requiringNew()
                .run(() -> memberRepository.update("status = ?1, keycloakId = ?2 where email = ?3",
                        MemberStatus.INVITED, accountId, BOB_EMAIL));
        // Dev Services' Keycloak has no mail server; pretend it sent the invitation like a configured one would.
        doAnswer(invocation -> {
            Object created = invocation.callRealMethod();
            invocation.<Member> getArgument(0).setStatus(MemberStatus.INVITED);
            return created;
        }).when(identityProvisioning).inviteMember(any(), anyString());

        given()
                .contentType(MediaType.APPLICATION_JSON)
                .body(invitation(BOB_EMAIL))
                .when()
                .post("/organization/my/members")
                .then()
                .statusCode(201)
                .body("firstName", is("Robert"))
                .body("status", is("INVITED"))
                .body("setupLink", is(nullValue()));

        verify(identityProvisioning).inviteMember(argThat(member -> BOB_EMAIL.equals(member.getEmail())),
                anyString());
        verify(membershipNotifier, never()).notifyAddedToOrganization(any(), any(), any(), any());
        assertTrue(mailbox.getMailsSentTo(BOB_EMAIL).isEmpty());

        QuarkusTransaction.requiringNew().run(() -> {
            Member bob = memberRepository.findByEmail(BOB_EMAIL);
            assertEquals(accountId, bob.getKeycloakId());
            assertEquals("Bob", bob.getFirstName());
            assertEquals(MemberStatus.INVITED, bob.getStatus());
            assertEquals(MemberStatus.INVITED,
                    bob.membershipIn(organizationRepository.findBySlug(GRUENES_HERZ)).orElseThrow().getStatus());
            assertEquals(Role.ADMIN, bob.getRole(organizationRepository.findBySlug(BUEHNEFREI)).orElseThrow());
        });
        // The existing identity provider account is reused, not replaced.
        assertEquals(1, users.searchByEmail(BOB_EMAIL, true).size());
        assertEquals(accountId, users.searchByEmail(BOB_EMAIL, true).get(0).getId());
        verify(identityProvisioning, never()).deleteUser(anyString());
    }

    @Test
    @DisplayName("tells a person who left hopps but still signs in by notice, not by a set-password invitation")
    void invitesAPersonWhoLeftButStillHasALogin() {
        // Someone who left their last organization: hopps knows them no longer, their login with a password remains.
        UserRepresentation account = new UserRepresentation();
        account.setEmail(NEW_EMAIL);
        account.setUsername(NEW_EMAIL);
        account.setEnabled(true);
        CredentialRepresentation password = new CredentialRepresentation();
        password.setType(CredentialRepresentation.PASSWORD);
        password.setValue("a-password-of-their-own");
        password.setTemporary(false);
        account.setCredentials(List.of(password));
        UsersResource users = keycloak.realm(realmName).users();
        users.create(account).close();
        String accountId = users.searchByEmail(NEW_EMAIL, true).get(0).getId();

        given()
                .contentType(MediaType.APPLICATION_JSON)
                .body(invitation(NEW_EMAIL))
                .when()
                .post("/organization/my/members")
                .then()
                .statusCode(201)
                .body("firstName", is("Robert"))
                .body("status", is("INVITED"))
                .body("setupLink", is(nullValue()));

        // hopps tells them itself, as for a person who works in another organization.
        List<Mail> mails = mailbox.getMailsSentTo(NEW_EMAIL);
        assertEquals(1, mails.size());
        assertTrue(mails.get(0).getSubject().contains("Grünes Herz e.V."), mails.get(0).getSubject());

        QuarkusTransaction.requiringNew().run(() -> {
            Member person = memberRepository.findByEmail(NEW_EMAIL);
            assertEquals(accountId, person.getKeycloakId());
            assertEquals(MemberStatus.INVITED,
                    person.membershipIn(organizationRepository.findBySlug(GRUENES_HERZ)).orElseThrow().getStatus());
        });
        // Their login is as it was: same account, same password, nothing to do before signing in.
        assertEquals(1, users.searchByEmail(NEW_EMAIL, true).size());
        assertEquals(1, users.get(accountId).credentials().size());
        assertTrue(users.get(accountId).toRepresentation().getRequiredActions().isEmpty());
        verify(identityProvisioning, never()).deleteUser(anyString());
        verify(identityProvisioning, never()).deleteUnusedUser(anyString());
    }

    @Test
    @DisplayName("finds the existing account whatever the capitalization of the entered address")
    void matchesTheAddressRegardlessOfCapitalization() {
        Map<String, Object> differentCase = withoutIdAndEmail(invite("Bob@Example.TEST"));

        verify(identityProvisioning, never()).inviteMember(any(), anyString());
        assertEquals("INVITED", differentCase.get("status"));
        assertEquals("Robert", differentCase.get("firstName"));
        assertEquals(1, mailbox.getMailsSentTo(BOB_EMAIL).size());
        QuarkusTransaction.requiringNew().run(() -> {
            Member bob = memberRepository.findByEmail(BOB_EMAIL);
            assertEquals(MemberStatus.INVITED,
                    bob.membershipIn(organizationRepository.findBySlug(GRUENES_HERZ)).orElseThrow().getStatus());
            assertEquals(BOB_EMAIL, bob.getEmail());
        });

        // Once a member, any capitalization is the same member.
        given()
                .contentType(MediaType.APPLICATION_JSON)
                .body(invitation("BOB@example.test"))
                .when()
                .post("/organization/my/members")
                .then()
                .statusCode(409)
                .body("code", is("ALREADY_MEMBER"));
    }

    @Test
    @DisplayName("links a person without any login yet to the identity provider account made for the invitation")
    void linksAPersonWithoutAnyLoginToTheNewAccount() {
        // Members from before accounts were provisioned have no identity provider account at all.
        QuarkusTransaction.requiringNew()
                .run(() -> memberRepository.update("status = ?1, keycloakId = null where email = ?2",
                        MemberStatus.NO_ACCESS, BOB_EMAIL));
        doAnswer(invocation -> {
            Object created = invocation.callRealMethod();
            invocation.<Member> getArgument(0).setStatus(MemberStatus.INVITED);
            return created;
        }).when(identityProvisioning).inviteMember(any(), anyString());

        given()
                .contentType(MediaType.APPLICATION_JSON)
                .body(invitation(BOB_EMAIL))
                .when()
                .post("/organization/my/members")
                .then()
                .statusCode(201)
                .body("status", is("INVITED"));

        String accountId = keycloak.realm(realmName).users().searchByEmail(BOB_EMAIL, true).get(0).getId();
        QuarkusTransaction.requiringNew().run(() -> {
            Member bob = memberRepository.findByEmail(BOB_EMAIL);
            // Without the id, the person could set a password but would not get in.
            assertEquals(accountId, bob.getKeycloakId());
            assertEquals(MemberStatus.INVITED, bob.getStatus());
            assertEquals(MemberStatus.INVITED,
                    bob.membershipIn(organizationRepository.findBySlug(GRUENES_HERZ)).orElseThrow().getStatus());
        });
    }

    @Test
    @DisplayName("shows only the id of a responsible member, not their account")
    void showsOnlyTheIdOfAResponsibleMember() {
        int bobId = invite(BOB_EMAIL).path("id");

        given()
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"name\":\"Fundraising & Spenden\",\"emoji\":\"\",\"responsibleMember\":{\"id\":" + bobId
                        + "}}")
                .when()
                .put("/bommel/{id}", GRUENES_HERZ_CHILD_BOMMEL)
                .then()
                .statusCode(200)
                .body("responsibleMember", is(Map.of("id", bobId)));

        given()
                .when()
                .get("/bommel/{id}", GRUENES_HERZ_CHILD_BOMMEL)
                .then()
                .statusCode(200)
                .body("responsibleMember", is(Map.of("id", bobId)));
    }

    @Test
    @DisplayName("never hands the account of a person who never logged in to the address of a correction")
    void correctingTheAddressNeverTakesOverAnAccountThatWasNeverUsed() {
        // Bob was invited to buehnefrei-ev and has never logged in: an account without a password.
        String accountId = bobNeverLoggedIn();
        pretendTheIdentityProviderSendsInvitations();
        int bobId = invite(BOB_EMAIL).path("id");

        // Emanuel tries to move Bob's invitation, and with it Bob's account, to an address of his own.
        ExtractableResponse<Response> corrected = correct(bobId,
                "{\"email\": \"" + EMANUEL_PRIVATE_EMAIL + "\"}");

        assertEquals(EMANUEL_PRIVATE_EMAIL, corrected.path("email"));
        assertEquals("Robert", corrected.path("firstName"));
        assertEquals("TREASURER", corrected.path("role"));
        int newId = corrected.path("id");
        assertTrue(newId != bobId, "the new address is an invitation of its own");
        QuarkusTransaction.requiringNew().run(() -> {
            Member bob = memberRepository.findById((long) bobId);
            assertEquals(BOB_EMAIL, bob.getEmail());
            assertEquals(accountId, bob.getKeycloakId());
            assertEquals("Bob", bob.getFirstName());
            assertEquals("Mustermann", bob.getLastName());
            assertEquals(MemberStatus.INVITED, bob.getStatus());
            assertTrue(bob.membershipIn(organizationRepository.findBySlug(GRUENES_HERZ)).isEmpty());
            MemberOrganization own = bob.membershipIn(organizationRepository.findBySlug(BUEHNEFREI)).orElseThrow();
            assertEquals(Role.ADMIN, own.getRole());
            assertEquals(MemberStatus.INVITED, own.getStatus());

            Member invited = memberRepository.findByEmail(EMANUEL_PRIVATE_EMAIL);
            assertEquals((long) newId, invited.id);
            assertTrue(!accountId.equals(invited.getKeycloakId()), "the new address has an account of its own");
            MemberOrganization invitation = invited.membershipIn(organizationRepository.findBySlug(GRUENES_HERZ))
                    .orElseThrow();
            assertEquals(Role.TREASURER, invitation.getRole());
            assertEquals("Robert", invitation.getInvitedFirstName());
            assertEquals("Baumeister", invitation.getInvitedLastName());
        });
        // Bob's account at the identity provider stays his.
        List<UserRepresentation> bobsAccounts = keycloak.realm(realmName).users().searchByEmail(BOB_EMAIL, true);
        assertEquals(1, bobsAccounts.size());
        assertEquals(accountId, bobsAccounts.get(0).getId());
        verify(identityProvisioning, never()).deleteUnusedUser(accountId);
    }

    @Test
    @DisplayName("takes a person with an account out of the organization and invites the corrected address instead")
    void correctingTheAddressOfAnExistingPersonInvitesTheNewAddress() {
        int bobId = invite(BOB_EMAIL).path("id");
        given()
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"name\":\"Fundraising & Spenden\",\"emoji\":\"\",\"responsibleMember\":{\"id\":" + bobId
                        + "}}")
                .when()
                .put("/bommel/{id}", GRUENES_HERZ_CHILD_BOMMEL)
                .then()
                .statusCode(200);

        ExtractableResponse<Response> corrected = correct(bobId, "{\"email\": \"" + CORRECTED_EMAIL + "\"}");

        assertEquals(CORRECTED_EMAIL, corrected.path("email"));
        assertEquals("Robert", corrected.path("firstName"));
        assertEquals("Baumeister", corrected.path("lastName"));
        assertTrue((int) corrected.path("id") != bobId);
        QuarkusTransaction.requiringNew().run(() -> {
            Member bob = memberRepository.findById((long) bobId);
            assertEquals(BOB_EMAIL, bob.getEmail());
            assertEquals(BOB_KEYCLOAK_ID, bob.getKeycloakId());
            assertEquals("Bob", bob.getFirstName());
            assertEquals(MemberStatus.ACTIVE, bob.getStatus());
            assertEquals(1, bob.getMemberships().size());
            assertEquals(Role.ADMIN, bob.getRole(organizationRepository.findBySlug(BUEHNEFREI)).orElseThrow());

            Member invited = memberRepository.findByEmail(CORRECTED_EMAIL);
            assertEquals(Role.TREASURER,
                    invited.getRole(organizationRepository.findBySlug(GRUENES_HERZ)).orElseThrow());
        });

        given()
                .when()
                .get("/organization/" + GRUENES_HERZ + "/members")
                .then()
                .statusCode(200)
                .body("find { it.email == '" + BOB_EMAIL + "' }", nullValue())
                .body("find { it.email == '" + CORRECTED_EMAIL + "' }.firstName", is("Robert"));
        // Bob is no longer responsible for anything in the organization he left.
        given()
                .when()
                .get("/bommel/{id}", GRUENES_HERZ_CHILD_BOMMEL)
                .then()
                .statusCode(200)
                .body("responsibleMember", nullValue());
    }

    @Test
    @DisplayName("answers a correction to the address of an existing account like one to an unused address")
    void correctingToAnExistingAccountAnswersLikeANewAddress() {
        pretendTheIdentityProviderSendsInvitations();
        int typo = invite(TYPO_EMAIL).path("id");
        int otherTypo = invite(OTHER_TYPO_EMAIL).path("id");

        ExtractableResponse<Response> toExisting = correct(typo, "{\"email\": \"Bob@Example.test\"}");
        ExtractableResponse<Response> toNew = correct(otherTypo, "{\"email\": \"" + NEW_EMAIL + "\"}");

        // Both are invitations of their own, so not even the id tells them apart.
        assertTrue((int) toExisting.path("id") != typo);
        assertTrue((int) toNew.path("id") != otherTypo);
        QuarkusTransaction.requiringNew().run(() -> {
            assertEquals(null, memberRepository.findById((long) typo));
            assertEquals(null, memberRepository.findById((long) otherTypo));
        });
        assertTrue(keycloak.realm(realmName).users().searchByEmail(OTHER_TYPO_EMAIL, true).isEmpty());

        assertEquals(BOB_EMAIL, toExisting.path("email"));
        assertEquals(NEW_EMAIL, toNew.path("email"));
        assertEquals(withoutIdAndEmail(toNew), withoutIdAndEmail(toExisting));
        assertEquals("INVITED", toExisting.path("status"));
        assertEquals("Robert", toExisting.path("firstName"));
        QuarkusTransaction.requiringNew().run(() -> {
            Member bob = memberRepository.findByEmail(BOB_EMAIL);
            assertEquals(BOB_KEYCLOAK_ID, bob.getKeycloakId());
            assertEquals("Bob", bob.getFirstName());
            assertEquals(Role.ADMIN, bob.getRole(organizationRepository.findBySlug(BUEHNEFREI)).orElseThrow());
            assertEquals(Role.TREASURER, bob.getRole(organizationRepository.findBySlug(GRUENES_HERZ)).orElseThrow());
            assertEquals(null, memberRepository.findByEmail(TYPO_EMAIL));
        });
        // The account made for the typo was never used and goes with the invitation.
        assertTrue(keycloak.realm(realmName).users().searchByEmail(TYPO_EMAIL, true).isEmpty());
    }

    @Test
    @DisplayName("rejects a correction to the address of a member of the organization as already a member")
    void correctingToTheAddressOfAMemberIsRejected() {
        pretendTheIdentityProviderSendsInvitations();
        int typo = invite(TYPO_EMAIL).path("id");

        given()
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"email\": \"" + EMANUEL_EMAIL + "\"}")
                .when()
                .put("/organization/my/members/{id}", typo)
                .then()
                .statusCode(409)
                .body("code", is("ALREADY_MEMBER"));

        QuarkusTransaction.requiringNew()
                .run(() -> assertEquals(TYPO_EMAIL,
                        memberRepository.findById((long) typo).getEmail()));
    }

    @Test
    @DisplayName("invites the corrected address anew and drops the person and account made for the old one")
    void correctingTheAddressOfANewAccountInvitesAnew() {
        int id = invite(NEW_EMAIL).path("id");
        String oldAccountId = keycloak.realm(realmName).users().searchByEmail(NEW_EMAIL, true).get(0).getId();
        pretendTheIdentityProviderSendsInvitations();

        ExtractableResponse<Response> corrected = correct(id, "{\"email\": \"" + CORRECTED_EMAIL + "\"}");

        int newId = corrected.path("id");
        assertTrue(newId != id, "every corrected address is an invitation of its own");
        assertEquals(CORRECTED_EMAIL, corrected.path("email"));
        assertEquals("INVITED", corrected.path("status"));
        UsersResource users = keycloak.realm(realmName).users();
        assertTrue(users.searchByEmail(NEW_EMAIL, true).isEmpty(), "the unused account is gone");
        String newAccountId = users.searchByEmail(CORRECTED_EMAIL, true).get(0).getId();
        verify(identityProvisioning).deleteUnusedUser(oldAccountId);
        QuarkusTransaction.requiringNew().run(() -> {
            assertEquals(null, memberRepository.findById((long) id), "the person made for the old address is gone");
            Member invited = memberRepository.findById((long) newId);
            assertEquals(CORRECTED_EMAIL, invited.getEmail());
            assertEquals(newAccountId, invited.getKeycloakId());
            assertEquals(MemberStatus.INVITED,
                    invited.membershipIn(organizationRepository.findBySlug(GRUENES_HERZ)).orElseThrow().getStatus());
        });
    }

    @Test
    @DisplayName("corrects only the invitation's name of a pending invitation, never the account's")
    void correctingTheNameOfAPendingInvitationLeavesTheAccount() {
        int bobId = invite(BOB_EMAIL).path("id");

        ExtractableResponse<Response> corrected = correct(bobId, "{\"firstName\": \"Roberta\"}");

        assertEquals(bobId, (int) corrected.path("id"));
        assertEquals("Roberta", corrected.path("firstName"));
        assertEquals("Baumeister", corrected.path("lastName"));
        QuarkusTransaction.requiringNew().run(() -> {
            Member bob = memberRepository.findById((long) bobId);
            assertEquals("Bob", bob.getFirstName());
            assertEquals("Mustermann", bob.getLastName());
            assertEquals(BOB_EMAIL, bob.getEmail());
            MemberOrganization invitation = bob.membershipIn(organizationRepository.findBySlug(GRUENES_HERZ))
                    .orElseThrow();
            assertEquals("Roberta", invitation.getInvitedFirstName());
            assertEquals("Baumeister", invitation.getInvitedLastName());
        });
    }

    @Test
    @DisplayName("corrects only the invitation's name of a new person who also manages an association")
    void correctingTheNameOfAnInvitedManagerLeavesTheAccount() {
        int id = invite(NEW_EMAIL).path("id");
        appointManager(id);

        correct(id, "{\"firstName\": \"Roberta\"}");

        QuarkusTransaction.requiringNew().run(() -> {
            Member person = memberRepository.findById((long) id);
            // The person is not there for the invitation alone: the account keeps its name.
            assertEquals("Robert", person.getFirstName());
            assertEquals("Roberta", person.membershipIn(organizationRepository.findBySlug(GRUENES_HERZ))
                    .orElseThrow()
                    .getInvitedFirstName());
        });
    }

    @Test
    @DisplayName("keeps a new person who also manages an association, and their account, when the address is corrected")
    void correctingTheAddressOfAnInvitedManagerKeepsThePerson() {
        int id = invite(NEW_EMAIL).path("id");
        String accountId = keycloak.realm(realmName).users().searchByEmail(NEW_EMAIL, true).get(0).getId();
        appointManager(id);
        pretendTheIdentityProviderSendsInvitations();

        ExtractableResponse<Response> corrected = correct(id, "{\"email\": \"" + CORRECTED_EMAIL + "\"}");

        assertTrue((int) corrected.path("id") != id);
        QuarkusTransaction.requiringNew().run(() -> {
            Member person = memberRepository.findById((long) id);
            assertNotNull(person, "the manager stays in hopps");
            assertEquals(NEW_EMAIL, person.getEmail());
            assertEquals(accountId, person.getKeycloakId());
            assertTrue(person.getMemberships().isEmpty());
        });
        assertFalse(keycloak.realm(realmName).users().searchByEmail(NEW_EMAIL, true).isEmpty(),
                "the manager's account stays");
        verify(identityProvisioning, never()).deleteUnusedUser(accountId);
    }

    /** Makes the person a manager of a new association, whose organizations do not include gruenes-herz-ev. */
    private void appointManager(long memberId) {
        QuarkusTransaction.requiringNew().run(() -> {
            Verband verband = new Verband("Landesverband Beispiel", "landesverband-beispiel", null);
            verbandRepository.persist(verband);
            verbandManagerRepository.persist(new VerbandManager(verband, memberRepository.findById(memberId)));
        });
    }

    @Test
    @DisplayName("marks a failed notice only on a membership that is still invited")
    void markingAFailedNoticeNeverUndoesAnActiveMembership() {
        long bobId = invite(BOB_EMAIL).<Integer> path("id");
        QuarkusTransaction.requiringNew().run(() -> membershipOf(bobId).setStatus(MemberStatus.ACTIVE));

        persistMemberDelegate.markInvitationFailed(bobId, organizationRepository.findBySlug(GRUENES_HERZ));
        QuarkusTransaction.requiringNew()
                .run(() -> assertEquals(MemberStatus.ACTIVE, membershipOf(bobId).getStatus()));

        QuarkusTransaction.requiringNew().run(() -> membershipOf(bobId).setStatus(MemberStatus.INVITED));
        persistMemberDelegate.markInvitationFailed(bobId, organizationRepository.findBySlug(GRUENES_HERZ));
        QuarkusTransaction.requiringNew()
                .run(() -> assertEquals(MemberStatus.INVITATION_FAILED, membershipOf(bobId).getStatus()));
    }

    private MemberOrganization membershipOf(long memberId) {
        return memberRepository.findById(memberId)
                .membershipIn(organizationRepository.findBySlug(GRUENES_HERZ))
                .orElseThrow();
    }

    @Test
    @DisplayName("leaves the name of a person who works in the organization to them while there can be several")
    void theNameOfAnActiveMemberIsTheirsToChange() {
        int bobId = invite(BOB_EMAIL).path("id");
        QuarkusTransaction.requiringNew()
                .run(() -> memberRepository.findById((long) bobId)
                        .membershipIn(organizationRepository.findBySlug(GRUENES_HERZ))
                        .orElseThrow()
                        .setStatus(MemberStatus.ACTIVE));

        given()
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"firstName\": \"Roberta\"}")
                .when()
                .put("/organization/my/members/{id}", bobId)
                .then()
                .statusCode(409)
                .body("code", is("NAME_MANAGED_BY_PERSON"));
        // The edit dialog sends the names along unchanged, which is no correction.
        correct(bobId, "{\"firstName\": \"Bob\", \"lastName\": \"Mustermann\"}");

        QuarkusTransaction.requiringNew().run(() -> {
            Member bob = memberRepository.findById((long) bobId);
            assertEquals("Bob", bob.getFirstName());
            assertEquals("Mustermann", bob.getLastName());
        });
    }

    @Test
    @DisplayName("keeps a name corrected before the first login once a new person works in the organization")
    @TestSecurity(user = NEW_EMAIL)
    @OidcSecurity(claims = @Claim(key = "sub", value = NEW_PERSON_SUB))
    void aNameCorrectedBeforeTheFirstLoginStaysForANewAccount() {
        // Emanuel invites a new address with a typo in the name and corrects it before the person logs in. The test
        // acts as the invited person, so Emanuel's steps go through the service.
        long id = QuarkusTransaction.requiringNew().call(() -> {
            Member invitation = new Member();
            invitation.setEmail(NEW_EMAIL);
            invitation.setFirstName("Robret");
            invitation.setLastName("Baumeister");
            return organizationMemberService.addMember(organizationRepository.findBySlug(GRUENES_HERZ), invitation,
                    Role.TREASURER, memberRepository.findByEmail(EMANUEL_EMAIL)).id;
        });
        QuarkusTransaction.requiringNew()
                .run(() -> organizationMemberService.updateMember(organizationRepository.findBySlug(GRUENES_HERZ),
                        id, new MemberUpdateInput("Robert", null, null), memberRepository.findByEmail(EMANUEL_EMAIL)));
        // The person sets a password and logs in; their token carries this subject.
        QuarkusTransaction.requiringNew()
                .run(() -> memberRepository.update("keycloakId = ?1 where id = ?2", NEW_PERSON_SUB, id));

        // Their first request works in gruenes-herz-ev, which makes the membership active.
        given()
                .when()
                .get("/organization/my")
                .then()
                .statusCode(200)
                .body("slug", is(GRUENES_HERZ));

        given()
                .when()
                .get("/organization/" + GRUENES_HERZ + "/members")
                .then()
                .statusCode(200)
                .body("find { it.email == '" + NEW_EMAIL + "' }.status", is("ACTIVE"))
                .body("find { it.email == '" + NEW_EMAIL + "' }.firstName", is("Robert"))
                .body("find { it.email == '" + NEW_EMAIL + "' }.lastName", is("Baumeister"));
    }

    @Test
    @DisplayName("never hands the inviting admin a set-password link for a person invited elsewhere")
    void neverHandsOutASetupLinkForAPersonInvitedElsewhere() {
        // Bob is pending in buehnefrei-ev without a usable identity provider account (a member from before accounts
        // were provisioned). The provider makes a new one and, without a mail server, returns a set-password link.
        QuarkusTransaction.requiringNew().run(() -> {
            Member bob = memberRepository.findByEmail(BOB_EMAIL);
            bob.setStatus(MemberStatus.NO_ACCESS);
            bob.setKeycloakId(null);
            bob.membershipIn(organizationRepository.findBySlug(BUEHNEFREI))
                    .orElseThrow()
                    .setStatus(MemberStatus.INVITED);
        });
        doAnswer(invocation -> {
            Object created = invocation.callRealMethod();
            Member standIn = invocation.getArgument(0);
            standIn.setStatus(MemberStatus.INVITATION_FAILED);
            standIn.setSetupLink("https://idp.example.test/set-password");
            return created;
        }).when(identityProvisioning).inviteMember(any(), anyString());

        given()
                .contentType(MediaType.APPLICATION_JSON)
                .body(invitation(BOB_EMAIL))
                .when()
                .post("/organization/my/members")
                .then()
                .statusCode(201)
                .body("status", is("INVITATION_FAILED"))
                .body("setupLink", is(nullValue()));

        QuarkusTransaction.requiringNew().run(() -> {
            Member bob = memberRepository.findByEmail(BOB_EMAIL);
            assertEquals(null, bob.getSetupLink());
            assertEquals(MemberStatus.INVITATION_FAILED,
                    bob.membershipIn(organizationRepository.findBySlug(GRUENES_HERZ)).orElseThrow().getStatus());
        });
    }

    @Test
    @DisplayName("does not add a membership to a person whose address changed while the invitation went out")
    void rejectsTheInvitationWhenThePersonsAddressChangedMeanwhile() {
        bobNeverLoggedIn();
        // While the identity provider sends the invitation, buehnefrei-ev moves Bob's own invitation elsewhere.
        doAnswer(invocation -> {
            Object created = invocation.callRealMethod();
            QuarkusTransaction.requiringNew()
                    .run(() -> memberRepository.update("email = ?1 where email = ?2", "bob.woanders@example.test",
                            BOB_EMAIL));
            return created;
        }).when(identityProvisioning).inviteMember(any(), anyString());

        given()
                .contentType(MediaType.APPLICATION_JSON)
                .body(invitation(BOB_EMAIL))
                .when()
                .post("/organization/my/members")
                .then()
                .statusCode(409)
                .body("code", is("INVITATION_CHANGED"));

        QuarkusTransaction.requiringNew().run(() -> {
            Member moved = memberRepository.findByEmail("bob.woanders@example.test");
            assertTrue(moved.membershipIn(organizationRepository.findBySlug(GRUENES_HERZ)).isEmpty());
            assertEquals(1, moved.getMemberships().size());
        });
    }

    @Test
    @DisplayName("keeps an invitation that was accepted while its address was being corrected")
    void keepsAnInvitationAcceptedWhileTheAddressWasCorrected() {
        int bobId = invite(BOB_EMAIL).path("id");
        // While the corrected address is invited, Bob starts working in gruenes-herz-ev.
        doAnswer(invocation -> {
            Object created = invocation.callRealMethod();
            QuarkusTransaction.requiringNew()
                    .run(() -> memberRepository.findById((long) bobId)
                            .membershipIn(organizationRepository.findBySlug(GRUENES_HERZ))
                            .orElseThrow()
                            .setStatus(MemberStatus.ACTIVE));
            return created;
        }).when(identityProvisioning).inviteMember(any(), anyString());

        given()
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"email\": \"" + CORRECTED_EMAIL + "\"}")
                .when()
                .put("/organization/my/members/{id}", bobId)
                .then()
                .statusCode(409)
                .body("code", is("INVITATION_CHANGED"));

        QuarkusTransaction.requiringNew().run(() -> {
            MemberOrganization membership = memberRepository.findById((long) bobId)
                    .membershipIn(organizationRepository.findBySlug(GRUENES_HERZ))
                    .orElseThrow();
            assertEquals(MemberStatus.ACTIVE, membership.getStatus());
        });
    }

    @Test
    @DisplayName("completes a correction when the old invitation was withdrawn meanwhile")
    void completesTheCorrectionWhenTheOldInvitationIsAlreadyGone() {
        int bobId = invite(BOB_EMAIL).path("id");
        // While the corrected address is invited, another admin takes Bob out of gruenes-herz-ev.
        doAnswer(invocation -> {
            Object created = invocation.callRealMethod();
            QuarkusTransaction.requiringNew()
                    .run(() -> memberRepository.findById((long) bobId)
                            .removeOrganization(organizationRepository.findBySlug(GRUENES_HERZ)));
            return created;
        }).when(identityProvisioning).inviteMember(any(), anyString());

        ExtractableResponse<Response> corrected = correct(bobId, "{\"email\": \"" + CORRECTED_EMAIL + "\"}");

        assertEquals(CORRECTED_EMAIL, corrected.path("email"));
        QuarkusTransaction.requiringNew().run(() -> {
            assertTrue(memberRepository.findById((long) bobId)
                    .membershipIn(organizationRepository.findBySlug(GRUENES_HERZ))
                    .isEmpty());
            assertTrue(memberRepository.findByEmail(CORRECTED_EMAIL)
                    .membershipIn(organizationRepository.findBySlug(GRUENES_HERZ))
                    .isPresent());
        });
    }

    @Test
    @DisplayName("never hands the inviting admin a set-password link while there can be several organizations")
    void neverHandsOutASetupLinkForANewAccount() {
        pretendTheIdentityProviderOnlyReturnsALink();

        given()
                .contentType(MediaType.APPLICATION_JSON)
                .body(invitation(NEW_EMAIL))
                .when()
                .post("/organization/my/members")
                .then()
                .statusCode(201)
                .body("status", is("INVITATION_FAILED"))
                .body("setupLink", is(nullValue()));
    }

    @Test
    @DisplayName("never hands out a set-password link when a new account's invitation is corrected to another address")
    void neverHandsOutASetupLinkWhenAnInvitationMoves() {
        int id = invite(NEW_EMAIL).path("id");
        pretendTheIdentityProviderOnlyReturnsALink();

        ExtractableResponse<Response> corrected = correct(id, "{\"email\": \"" + CORRECTED_EMAIL + "\"}");

        assertTrue((int) corrected.path("id") != id);
        assertEquals("INVITATION_FAILED", corrected.path("status"));
        assertEquals(null, (String) corrected.path("setupLink"));
    }

    /**
     * Authentik without an email stage: the account is made, nothing is emailed, and a set-password link comes back for
     * the inviting admin.
     */
    private void pretendTheIdentityProviderOnlyReturnsALink() {
        doAnswer(invocation -> {
            Object created = invocation.callRealMethod();
            Member invited = invocation.getArgument(0);
            invited.setStatus(MemberStatus.INVITATION_FAILED);
            invited.setSetupLink("https://idp.example.test/set-password");
            return created;
        }).when(identityProvisioning).inviteMember(any(), anyString());
    }

    /**
     * Makes Bob a person who was invited to buehnefrei-ev and never logged in: an identity provider account without a
     * password, and neither the person nor the membership active. The test realm has no users of its own, so the
     * account is made here.
     *
     * @return the id of Bob's identity provider account
     */
    private String bobNeverLoggedIn() {
        UserRepresentation account = new UserRepresentation();
        account.setEmail(BOB_EMAIL);
        account.setUsername(BOB_EMAIL);
        account.setEnabled(true);
        UsersResource users = keycloak.realm(realmName).users();
        users.create(account).close();
        String accountId = users.searchByEmail(BOB_EMAIL, true).get(0).getId();
        QuarkusTransaction.requiringNew().run(() -> {
            Member bob = memberRepository.findByEmail(BOB_EMAIL);
            bob.setStatus(MemberStatus.INVITED);
            bob.setKeycloakId(accountId);
            bob.membershipIn(organizationRepository.findBySlug(BUEHNEFREI))
                    .orElseThrow()
                    .setStatus(MemberStatus.INVITED);
        });
        return accountId;
    }

    /** Dev Services' Keycloak has no mail server; pretend it sent the invitation like a configured one would. */
    private void pretendTheIdentityProviderSendsInvitations() {
        doAnswer(invocation -> {
            Object created = invocation.callRealMethod();
            invocation.<Member> getArgument(0).setStatus(MemberStatus.INVITED);
            return created;
        }).when(identityProvisioning).inviteMember(any(), anyString());
    }

    private ExtractableResponse<Response> correct(int memberId, String body) {
        return given()
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .when()
                .put("/organization/my/members/{id}", memberId)
                .then()
                .statusCode(200)
                .extract();
    }

    private static String invitation(String email) {
        return """
                {"firstName": "Robert", "lastName": "Baumeister", "email": "%s", "position": "Kassenwart",
                 "role": "TREASURER"}
                """.formatted(email);
    }

    private ExtractableResponse<Response> invite(String email) {
        return given()
                .contentType(MediaType.APPLICATION_JSON)
                .body(invitation(email))
                .when()
                .post("/organization/my/members")
                .then()
                .statusCode(201)
                .extract();
    }

    /**
     * Invites the existing account and the new address, both typed with capitals, and checks that the answers differ in
     * nothing but the id: the email comes back lowercased in both, not as stored for one and as typed for the other.
     *
     * @return the answer for the existing account, without its id
     */
    private Map<String, Object> sameAnswerExceptId(String existingAddress, String newAddress) {
        ExtractableResponse<Response> existing = invite(existingAddress);
        ExtractableResponse<Response> fresh = invite(newAddress);

        assertEquals(BOB_EMAIL, existing.path("email"));
        assertEquals(NEW_EMAIL, fresh.path("email"));
        Map<String, Object> existingBody = withoutIdAndEmail(existing);
        assertEquals(withoutIdAndEmail(fresh), existingBody);
        return existingBody;
    }

    private static Map<String, Object> withoutIdAndEmail(ExtractableResponse<Response> response) {
        Map<String, Object> body = new HashMap<>(response.jsonPath().getMap(""));
        body.remove("id");
        body.remove("email");
        return body;
    }
}
