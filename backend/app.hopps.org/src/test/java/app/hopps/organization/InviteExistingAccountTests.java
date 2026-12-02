package app.hopps.organization;

import app.hopps.member.domain.Member;
import app.hopps.member.domain.MemberOrganization;
import app.hopps.member.domain.MemberStatus;
import app.hopps.member.domain.Role;
import app.hopps.member.repository.MemberRepository;
import app.hopps.organization.repository.OrganizationRepository;
import app.hopps.organization.service.KeycloakIdentityProvisioningService;
import app.hopps.organization.service.MembershipNotifier;
import app.hopps.shared.bootstrap.TestdataBootstrapper;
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
import org.keycloak.representations.idm.UserRepresentation;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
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
    Keycloak keycloak;

    @Inject
    @ConfigProperty(name = "app.hopps.org.auth.realm-name")
    String realmName;

    @Inject
    @ConfigProperty(name = "app.hopps.org.auth.invitation.redirect-uri")
    String spaUrl;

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
            boolean created = (boolean) invocation.callRealMethod();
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
            boolean created = (boolean) invocation.callRealMethod();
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
            boolean created = (boolean) invocation.callRealMethod();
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
