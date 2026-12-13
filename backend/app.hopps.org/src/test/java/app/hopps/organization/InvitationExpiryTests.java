package app.hopps.organization;

import app.hopps.member.domain.Member;
import app.hopps.member.domain.MemberOrganization;
import app.hopps.member.domain.MemberStatus;
import app.hopps.member.domain.Role;
import app.hopps.member.repository.MemberRepository;
import app.hopps.member.service.InvitationRetention;
import app.hopps.organization.repository.OrganizationRepository;
import app.hopps.organization.service.InvitationChangedException;
import app.hopps.organization.service.KeycloakIdentityProvisioningService;
import app.hopps.organization.service.PersistMemberDelegate;
import app.hopps.shared.bootstrap.TestdataBootstrapper;
import app.hopps.verband.domain.Verband;
import app.hopps.verband.domain.VerbandManager;
import app.hopps.verband.repository.VerbandManagerRepository;
import app.hopps.verband.repository.VerbandRepository;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.mockito.InjectSpy;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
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

import java.time.Duration;
import java.time.Instant;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * Removing a person and letting invitations expire, with the identity provider accounts hopps created for them.
 * Emanuel, the owner of gruenes-herz-ev, invites a new address; the period of invitations is 30 days in the test
 * profile.
 */
@QuarkusTest
@TestSecurity(user = "emanuel_urban@domain.none")
@OidcSecurity(claims = @Claim(key = "sub", value = "00000000-0000-0000-0000-000000000002"))
class InvitationExpiryTests {

    private static final String NEW_EMAIL = "einladung-laeuft-ab@example.test";
    private static final String GRUENES_HERZ = "gruenes-herz-ev";
    private static final String BUEHNEFREI = "buehnefrei-ev";
    private static final Instant NOW = Instant.now();

    @Inject
    Flyway flyway;

    @Inject
    TestdataBootstrapper testdataBootstrapper;

    @Inject
    MemberRepository memberRepository;

    @Inject
    OrganizationRepository organizationRepository;

    @Inject
    VerbandRepository verbandRepository;

    @Inject
    VerbandManagerRepository verbandManagerRepository;

    @Inject
    InvitationRetention invitationRetention;

    @Inject
    PersistMemberDelegate persistMemberDelegate;

    @Inject
    Keycloak keycloak;

    @Inject
    @ConfigProperty(name = "app.hopps.org.auth.realm-name")
    String realmName;

    @InjectSpy
    KeycloakIdentityProvisioningService identityProvisioning;

    @BeforeEach
    void setUp() {
        flyway.clean();
        flyway.migrate();
        testdataBootstrapper.loadTestdata();
        removeIdentityProviderAccounts();
    }

    /** Leaves the identity provider shared with the other test classes as it was. */
    @AfterEach
    void removeIdentityProviderAccounts() {
        UsersResource users = users();
        users.searchByEmail(NEW_EMAIL, true).forEach(user -> users.delete(user.getId()).close());
    }

    @Test
    @DisplayName("deletes the account hopps created when the person is removed from their last organization")
    void removingDeletesTheAccountHoppsCreated() {
        long id = invite();
        assertTrue(accountExists());

        remove(id);

        assertNull(QuarkusTransaction.requiringNew().call(() -> memberRepository.findById(id)));
        assertFalse(accountExists());
    }

    @Test
    @DisplayName("keeps a used account of a person who never worked in hopps when they are removed")
    void removingKeepsAUsedAccountOfSomeoneWhoNeverWorkedInHopps() {
        long id = invite();
        setPassword();

        remove(id);

        assertNull(QuarkusTransaction.requiringNew().call(() -> memberRepository.findById(id)));
        assertTrue(accountExists());
    }

    @Test
    @DisplayName("deletes the used account hopps created of a person who worked in hopps when they are removed")
    void removingDeletesTheUsedAccountOfAnActiveMember() {
        long id = invite();
        setPassword();
        QuarkusTransaction.requiringNew().run(() -> {
            Member member = memberRepository.findById(id);
            member.setStatus(MemberStatus.ACTIVE);
            entryOf(member).setStatus(MemberStatus.ACTIVE);
        });

        remove(id);

        assertFalse(accountExists());
    }

    @Test
    @DisplayName("keeps an account hopps did not create when the person is removed")
    void removingKeepsAnAccountFromBefore() {
        long id = invite();
        QuarkusTransaction.requiringNew()
                .run(() -> memberRepository.update("accountCreatedByHopps = false where id = ?1", id));

        remove(id);

        assertNull(QuarkusTransaction.requiringNew().call(() -> memberRepository.findById(id)));
        assertTrue(accountExists());
        verify(identityProvisioning, never()).deleteUser(anyString());
    }

    @Test
    @DisplayName("keeps the account of a person who stays in another organization")
    void removingKeepsTheAccountWhileAnotherMembershipIsLeft() {
        long id = invite();
        QuarkusTransaction.requiringNew()
                .run(() -> memberRepository.findById(id)
                        .addOrganization(organizationRepository.findBySlug(BUEHNEFREI), Role.VIEWER));

        remove(id);

        assertNotNull(QuarkusTransaction.requiringNew().call(() -> memberRepository.findById(id)));
        assertTrue(accountExists());
        verify(identityProvisioning, never()).deleteUser(anyString());
    }

    @Test
    @DisplayName("keeps the person and account of an association manager who is removed from their organization")
    void removingKeepsAnAssociationManager() {
        long id = invite();
        QuarkusTransaction.requiringNew().run(() -> {
            Verband verband = new Verband("Landesverband Beispiel", "landesverband-beispiel", null);
            verbandRepository.persist(verband);
            verbandManagerRepository.persist(new VerbandManager(verband, memberRepository.findById(id)));
        });

        remove(id);

        assertNotNull(QuarkusTransaction.requiringNew().call(() -> memberRepository.findById(id)));
        assertTrue(accountExists());
    }

    @Test
    @DisplayName("lets an invitation expire after the period and deletes its unused account")
    void expiresAnOldInvitationAndDeletesItsAccount() {
        long id = invite();
        sentAt(id, NOW.minus(Duration.ofDays(31)));

        assertTrue(invitationRetention.prune(NOW).orElseThrow().deleted() >= 1);

        QuarkusTransaction.requiringNew().run(() -> {
            Member member = memberRepository.findById(id);
            assertEquals(MemberStatus.EXPIRED, entryOf(member).getStatus());
            // An expired invitation is no membership.
            assertTrue(member.getMemberships().isEmpty());
            assertNull(member.getKeycloakId());
            assertEquals(MemberStatus.NO_ACCESS, member.getStatus());
        });
        assertFalse(accountExists());
        given().when()
                .get("/organization/my/members")
                .then()
                .statusCode(200)
                .body("find { it.id == %d }.status".formatted(id), is("EXPIRED"))
                .body("find { it.id == %d }.firstName".formatted(id), is("Erika"));
    }

    @Test
    @DisplayName("tries again in the next run when the account could not be deleted")
    void retriesAFailedAccountDeletion() {
        long id = invite();
        sentAt(id, NOW.minus(Duration.ofDays(31)));
        // The identity provider is down in the first run.
        doReturn(false).doCallRealMethod().when(identityProvisioning).deleteUnusedUser(anyString());

        invitationRetention.prune(NOW);
        assertTrue(accountExists());

        invitationRetention.prune(NOW.plus(Duration.ofDays(1)));

        assertFalse(accountExists());
        QuarkusTransaction.requiringNew()
                .run(() -> assertNull(memberRepository.findById(id).getKeycloakId()));
    }

    @Test
    @DisplayName("refuses an invitation that went to the account the job deleted meanwhile")
    void refusesAnInvitationToTheDeletedAccount() {
        long id = invite();
        sentAt(id, NOW.minus(Duration.ofDays(31)));
        invitationRetention.prune(NOW);

        // An invitation again whose identity provider call linked the account the person had before the job deleted
        // it: it reaches the person only now, with no new account to take over.
        assertThrows(InvitationChangedException.class,
                () -> persistMemberDelegate.addMembership(id, NEW_EMAIL,
                        organizationRepository.findBySlug(GRUENES_HERZ),
                        Role.TREASURER, "Erika", "Mustermann", MemberStatus.INVITED, null, false));

        QuarkusTransaction.requiringNew()
                .run(() -> assertEquals(MemberStatus.EXPIRED, entryOf(memberRepository.findById(id)).getStatus()));
    }

    @Test
    @DisplayName("keeps an invitation that is not older than the period")
    void keepsARecentInvitation() {
        long id = invite();
        sentAt(id, NOW.minus(Duration.ofDays(29)));

        invitationRetention.prune(NOW);

        QuarkusTransaction.requiringNew()
                .run(() -> assertEquals(MemberStatus.INVITED, entryOf(memberRepository.findById(id)).getStatus()));
        assertTrue(accountExists());
    }

    @Test
    @DisplayName("lets the invitation expire but keeps an account whose password was set")
    void keepsAUsedAccount() {
        long id = invite();
        sentAt(id, NOW.minus(Duration.ofDays(31)));
        setPassword();

        invitationRetention.prune(NOW);

        QuarkusTransaction.requiringNew().run(() -> {
            Member member = memberRepository.findById(id);
            assertEquals(MemberStatus.EXPIRED, entryOf(member).getStatus());
            assertNotNull(member.getKeycloakId());
        });
        assertTrue(accountExists());
    }

    @Test
    @DisplayName("lets the invitation expire but keeps the account of a person with another membership")
    void keepsTheAccountOfAPersonWithAnotherMembership() {
        long id = invite();
        sentAt(id, NOW.minus(Duration.ofDays(31)));
        QuarkusTransaction.requiringNew()
                .run(() -> memberRepository.findById(id)
                        .addOrganization(organizationRepository.findBySlug(BUEHNEFREI), Role.VIEWER));

        invitationRetention.prune(NOW);

        QuarkusTransaction.requiringNew()
                .run(() -> assertEquals(MemberStatus.EXPIRED, entryOf(memberRepository.findById(id)).getStatus()));
        assertTrue(accountExists());
        verify(identityProvisioning, never()).deleteUnusedUser(anyString());
    }

    @Test
    @DisplayName("invites a person again under the same entry after their invitation expired")
    void invitesAgainAfterExpiry() {
        long id = invite();
        sentAt(id, NOW.minus(Duration.ofDays(31)));
        invitationRetention.prune(NOW);
        assertFalse(accountExists());

        long again = invite();

        assertEquals(id, again);
        assertTrue(accountExists());
        QuarkusTransaction.requiringNew().run(() -> {
            Member member = memberRepository.findById(id);
            MemberOrganization entry = entryOf(member);
            assertEquals(MemberStatus.INVITED, entry.getStatus());
            assertTrue(entry.getInvitedAt().isAfter(NOW.minus(Duration.ofMinutes(5))));
            assertEquals(account().getId(), member.getKeycloakId());
            assertTrue(member.isAccountCreatedByHopps());
            assertEquals(1, member.getMemberships().size());
        });
    }

    @Test
    @DisplayName("takes an expired invitation off the member list and deletes the person")
    void removesAnExpiredInvitation() {
        long id = invite();
        sentAt(id, NOW.minus(Duration.ofDays(31)));
        invitationRetention.prune(NOW);

        remove(id);

        assertNull(QuarkusTransaction.requiringNew().call(() -> memberRepository.findById(id)));
    }

    private long invite() {
        return given()
                .contentType(MediaType.APPLICATION_JSON)
                .body("""
                        {"firstName": "Erika", "lastName": "Mustermann", "email": "%s", "role": "TREASURER"}
                        """.formatted(NEW_EMAIL))
                .when()
                .post("/organization/my/members")
                .then()
                .statusCode(201)
                .extract()
                .<Integer> path("id")
                .longValue();
    }

    private void remove(long id) {
        given().when().delete("/organization/my/members/{id}", id).then().statusCode(204);
    }

    private void sentAt(long memberId, Instant sentAt) {
        QuarkusTransaction.requiringNew()
                .run(() -> memberRepository.getEntityManager()
                        .createQuery(
                                "update MemberOrganization mo set mo.invitedAt = :sentAt where mo.member.id = :memberId")
                        .setParameter("sentAt", sentAt)
                        .setParameter("memberId", memberId)
                        .executeUpdate());
    }

    private MemberOrganization entryOf(Member member) {
        return member.listedIn(organizationRepository.findBySlug(GRUENES_HERZ)).orElseThrow();
    }

    /** The invited person sets a password at Keycloak: the account is used. */
    private void setPassword() {
        CredentialRepresentation password = new CredentialRepresentation();
        password.setType(CredentialRepresentation.PASSWORD);
        password.setValue("ein-langes-passwort");
        password.setTemporary(false);
        users().get(account().getId()).resetPassword(password);
    }

    private UsersResource users() {
        return keycloak.realm(realmName).users();
    }

    private boolean accountExists() {
        return !users().searchByEmail(NEW_EMAIL, true).isEmpty();
    }

    private UserRepresentation account() {
        return users().searchByEmail(NEW_EMAIL, true).getFirst();
    }
}
