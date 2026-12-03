package app.hopps.member;

import app.hopps.member.domain.Member;
import app.hopps.member.domain.MemberOrganization;
import app.hopps.member.domain.MemberStatus;
import app.hopps.member.domain.Role;
import app.hopps.member.repository.MemberRepository;
import app.hopps.organization.repository.OrganizationRepository;
import app.hopps.shared.bootstrap.TestdataBootstrapper;
import app.hopps.shared.security.RequestedOrganization;
import io.agroal.api.AgroalDataSource;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import jakarta.inject.Inject;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

import static io.restassured.RestAssured.given;
import static io.restassured.http.ContentType.JSON;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Every membership has its own invitation status and the name the person was invited under. It turns
 * {@link MemberStatus#ACTIVE} only once the person works in exactly that organization, and until then the member list
 * shows the invitation name rather than the account's.
 * <p>
 * Emanuel (member 2) owns gruenes-herz-ev in the testdata; here he additionally becomes a viewer in buehnefrei-ev, and
 * both memberships are put back into the invited state.
 */
@QuarkusTest
@TestSecurity(user = "emanuel_urban@domain.none")
@OidcSecurity(claims = @Claim(key = "sub", value = MembershipStatusTests.EMANUEL))
class MembershipStatusTests {

    static final String EMANUEL = "00000000-0000-0000-0000-000000000002";
    private static final String EMANUEL_EMAIL = "emanuel_urban@domain.none";
    /** Hartlieb, member of gruenes-herz-ev only in the testdata. */
    private static final long HARTLIEB = 3;
    private static final String HARTLIEB_EMAIL = "hartlieb-reuter@xyz.none";

    private static final String GRUENES_HERZ = "gruenes-herz-ev";
    private static final String BUEHNEFREI = "buehnefrei-ev";

    @Inject
    Flyway flyway;

    @Inject
    TestdataBootstrapper testdataBootstrapper;

    @Inject
    OrganizationRepository organizationRepository;

    @Inject
    MemberRepository memberRepository;

    @Inject
    AgroalDataSource dataSource;

    @BeforeEach
    void setUp() {
        flyway.clean();
        flyway.migrate();
        testdataBootstrapper.loadTestdata();

        QuarkusTransaction.requiringNew().run(() -> {
            Member emanuel = memberRepository.findByKeycloakId(EMANUEL);
            emanuel.addOrganization(organizationRepository.findBySlug(BUEHNEFREI), Role.VIEWER);
        });
        invite(GRUENES_HERZ, "Emma", "Eingeladen-Grün");
        invite(BUEHNEFREI, "Emil", "Eingeladen-Bühne");
    }

    @Test
    void workingInAnOrganizationActivatesOnlyThatMembership() {
        given().get(prefixed(BUEHNEFREI, "/organization/my"))
                .then()
                .statusCode(200)
                .body("slug", is(BUEHNEFREI));

        assertEquals(MemberStatus.ACTIVE, membershipStatus(BUEHNEFREI));
        assertEquals(MemberStatus.INVITED, membershipStatus(GRUENES_HERZ));
    }

    @Test
    void requestsScopedThroughTheOrganizationContextActivateTheMembershipToo() {
        given().get(prefixed(BUEHNEFREI, "/transactions"))
                .then()
                .statusCode(200);

        assertEquals(MemberStatus.ACTIVE, membershipStatus(BUEHNEFREI));
        assertEquals(MemberStatus.INVITED, membershipStatus(GRUENES_HERZ));
    }

    @Test
    void withoutPrefixTheDefaultOrganizationsMembershipIsActivated() {
        // Without a prefix the oldest membership applies: gruenes-herz-ev.
        given().get("/organization/my")
                .then()
                .statusCode(200)
                .body("slug", is(GRUENES_HERZ));

        assertEquals(MemberStatus.ACTIVE, membershipStatus(GRUENES_HERZ));
        assertEquals(MemberStatus.INVITED, membershipStatus(BUEHNEFREI));
    }

    @Test
    void memberListShowsStatusAndInvitationNameOfThatMembership() {
        given().get(prefixed(BUEHNEFREI, "/organization/my")).then().statusCode(200);

        // Listed while working in buehnefrei-ev, so gruenes-herz-ev is not activated by the listing itself.
        given().get(prefixed(BUEHNEFREI, "/organization/" + GRUENES_HERZ + "/members"))
                .then()
                .statusCode(200)
                .body(entry("status"), is("INVITED"))
                .body(entry("firstName"), is("Emma"))
                .body(entry("lastName"), is("Eingeladen-Grün"));

        given().get(prefixed(BUEHNEFREI, "/organization/" + BUEHNEFREI + "/members"))
                .then()
                .statusCode(200)
                .body(entry("status"), is("ACTIVE"))
                .body(entry("firstName"), is("Emanuel"))
                .body(entry("lastName"), is("Urban"));
    }

    @Test
    void invitingSomeoneStoresStatusAndNameOnTheMembership() {
        given().contentType(JSON)
                .body("""
                        {"firstName": "Kim", "lastName": "Rakete", "email": "kim.rakete@example.test"}
                        """)
                .post(prefixed(GRUENES_HERZ, "/organization/my/members"))
                .then()
                .statusCode(201)
                // Dev Services' realm has no mail server, so the invitation email cannot go out.
                .body("status", is("INVITATION_FAILED"));

        QuarkusTransaction.requiringNew().run(() -> {
            MemberOrganization membership = memberRepository.findByEmail("kim.rakete@example.test")
                    .membershipIn(organizationRepository.findBySlug(GRUENES_HERZ))
                    .orElseThrow();
            assertEquals(MemberStatus.INVITATION_FAILED, membership.getStatus());
            assertEquals("Kim", membership.getInvitedFirstName());
            assertEquals("Rakete", membership.getInvitedLastName());
        });
    }

    @Test
    void correctingANameChangesOnlyTheInvitationInTheOwnOrganization() {
        inviteHartliebIntoBoth();

        // Emanuel owns gruenes-herz-ev and corrects the first name there.
        given().contentType(JSON)
                .body("{\"firstName\": \"Hartmut\"}")
                .put(prefixed(GRUENES_HERZ, "/organization/my/members/" + HARTLIEB))
                .then()
                .statusCode(200)
                .body("firstName", is("Hartmut"))
                .body("lastName", is("Grün-Name"));

        given().get(prefixed(GRUENES_HERZ, "/organization/" + GRUENES_HERZ + "/members"))
                .then()
                .statusCode(200)
                .body(entry(HARTLIEB_EMAIL, "firstName"), is("Hartmut"))
                .body(entry(HARTLIEB_EMAIL, "lastName"), is("Grün-Name"));

        given().get(prefixed(GRUENES_HERZ, "/organization/" + BUEHNEFREI + "/members"))
                .then()
                .statusCode(200)
                .body(entry(HARTLIEB_EMAIL, "status"), is("INVITED"))
                .body(entry(HARTLIEB_EMAIL, "firstName"), is("Hartwig"))
                .body(entry(HARTLIEB_EMAIL, "lastName"), is("Bühne-Name"));
    }

    @Test
    void correctingOnlyTheEmailKeepsTheInvitationName() {
        inviteHartliebIntoBoth();
        // Hartlieb has never logged in, but is in another organization: the corrected address becomes an invitation
        // of its own under the same name, and Hartlieb keeps his address there.
        QuarkusTransaction.requiringNew()
                .run(() -> memberRepository.findById(HARTLIEB).setStatus(MemberStatus.INVITED));

        given().contentType(JSON)
                .body("{\"email\": \"hartlieb.neu@example.test\"}")
                .put(prefixed(GRUENES_HERZ, "/organization/my/members/" + HARTLIEB))
                .then()
                .statusCode(200)
                .body("firstName", is("Harti"))
                .body("lastName", is("Grün-Name"));

        given().get(prefixed(GRUENES_HERZ, "/organization/" + GRUENES_HERZ + "/members"))
                .then()
                .statusCode(200)
                .body(entry("hartlieb.neu@example.test", "firstName"), is("Harti"))
                .body(entry("hartlieb.neu@example.test", "lastName"), is("Grün-Name"))
                .body(entry(HARTLIEB_EMAIL, "firstName"), is(nullValue()));

        given().get(prefixed(GRUENES_HERZ, "/organization/" + BUEHNEFREI + "/members"))
                .then()
                .statusCode(200)
                .body(entry(HARTLIEB_EMAIL, "firstName"), is("Hartwig"))
                .body(entry(HARTLIEB_EMAIL, "lastName"), is("Bühne-Name"))
                .body(entry("hartlieb.neu@example.test", "firstName"), is(nullValue()));
    }

    /**
     * V1.0.47 gives every existing membership the status of its person, and pending ones the person's name as the
     * invitation name. The test migrates up to the version before, prepares persons in different states and then runs
     * the migration.
     */
    @Test
    void migrationTakesStatusAndNameFromThePerson() throws SQLException {
        flyway.clean();
        Flyway.configure()
                .configuration(flyway.getConfiguration())
                .target("1.0.46")
                .load()
                .migrate();
        testdataBootstrapper.loadTestdata();

        // Hartlieb (3) is invited, Elgard (4)'s invitation failed, Gerald (5) has no access; Emanuel (2) is active.
        execute("update member set status = 'INVITED' where id = 3");
        execute("update member set status = 'INVITATION_FAILED' where id = 4");
        execute("update member set status = 'NO_ACCESS' where id = 5");
        // A second membership of the invited person, in kaeltekrieger (organization 3).
        execute("insert into member_verein (id, member_id, organizations_id, role)"
                + " values (nextval('member_verein_seq'), 3, 3, 'VIEWER')");

        flyway.migrate();

        assertEquals("ACTIVE", membershipColumn(2, 2, "status"));
        assertNull(membershipColumn(2, 2, "invited_first_name"));
        assertNull(membershipColumn(2, 2, "invited_last_name"));

        assertEquals("INVITED", membershipColumn(3, 2, "status"));
        assertEquals("INVITED", membershipColumn(3, 3, "status"));
        assertEquals("Hartlieb", membershipColumn(3, 3, "invited_first_name"));
        assertEquals("Reuter", membershipColumn(3, 3, "invited_last_name"));

        assertEquals("INVITATION_FAILED", membershipColumn(4, 2, "status"));
        assertEquals("Elgard", membershipColumn(4, 2, "invited_first_name"));

        assertEquals("NO_ACCESS", membershipColumn(5, 2, "status"));
    }

    /** Puts Emanuel's membership in the organization back into the invited state, under the given name. */
    private void invite(String slug, String firstName, String lastName) {
        invite(memberRepository.findByKeycloakId(EMANUEL).id, slug, firstName, lastName);
    }

    /**
     * Hartlieb, member of gruenes-herz-ev in the testdata, additionally becomes a viewer in buehnefrei-ev; both
     * memberships are pending, each under its own invitation name.
     */
    private void inviteHartliebIntoBoth() {
        QuarkusTransaction.requiringNew()
                .run(() -> memberRepository.findById(HARTLIEB)
                        .addOrganization(organizationRepository.findBySlug(BUEHNEFREI), Role.VIEWER));
        invite(HARTLIEB, GRUENES_HERZ, "Harti", "Grün-Name");
        invite(HARTLIEB, BUEHNEFREI, "Hartwig", "Bühne-Name");
    }

    /** Puts the member's membership in the organization into the invited state, under the given name. */
    private void invite(long memberId, String slug, String firstName, String lastName) {
        QuarkusTransaction.requiringNew().run(() -> {
            MemberOrganization membership = memberRepository.findById(memberId)
                    .membershipIn(organizationRepository.findBySlug(slug))
                    .orElseThrow();
            membership.setStatus(MemberStatus.INVITED);
            membership.setInvitedFirstName(firstName);
            membership.setInvitedLastName(lastName);
        });
    }

    private MemberStatus membershipStatus(String slug) {
        return QuarkusTransaction.requiringNew()
                .call(() -> memberRepository.findByKeycloakId(EMANUEL)
                        .membershipIn(organizationRepository.findBySlug(slug))
                        .orElseThrow()
                        .getStatus());
    }

    /** GPath to a field of Emanuel's entry in a member list. */
    private static String entry(String field) {
        return entry(EMANUEL_EMAIL, field);
    }

    /** GPath to a field of the entry with the given email in a member list. */
    private static String entry(String email, String field) {
        return "find { it.email == '" + email + "' }." + field;
    }

    /** The path as sent for the organization {@code slug}: {@code /v/{slug}/…}. */
    private static String prefixed(String slug, String path) {
        return RequestedOrganization.PREFIX + slug + path;
    }

    private void execute(String sql) throws SQLException {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.executeUpdate();
        }
    }

    private String membershipColumn(long memberId, long organizationId, String column) throws SQLException {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "select " + column + " from member_verein where member_id = ? and organizations_id = ?")) {
            statement.setLong(1, memberId);
            statement.setLong(2, organizationId);
            try (ResultSet result = statement.executeQuery()) {
                result.next();
                return result.getString(1);
            }
        }
    }
}
