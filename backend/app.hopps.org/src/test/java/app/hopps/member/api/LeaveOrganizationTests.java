package app.hopps.member.api;

import app.hopps.bommel.domain.Bommel;
import app.hopps.bommel.repository.BommelRepository;
import app.hopps.member.domain.Member;
import app.hopps.member.domain.Role;
import app.hopps.member.repository.MemberRepository;
import app.hopps.organization.domain.Organization;
import app.hopps.organization.repository.OrganizationRepository;
import app.hopps.organization.service.KeycloakIdentityProvisioningService;
import app.hopps.organization.service.OrganizationMemberService;
import app.hopps.shared.bootstrap.TestdataBootstrapper;
import app.hopps.shared.security.RequestedOrganization;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.mockito.InjectSpy;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import jakarta.inject.Inject;
import jakarta.ws.rs.ClientErrorException;
import jakarta.ws.rs.ForbiddenException;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * Members leave an organization themselves with {@code DELETE /member/me/organizations/{slug}}.
 * <p>
 * Hartlieb (treasurer of gruenes-herz-ev in the testdata) additionally becomes a viewer in kaeltekrieger and the
 * responsible person of a bommel in each. Emanuel is the only owner of gruenes-herz-ev.
 */
@QuarkusTest
@TestSecurity(user = "hartlieb-reuter@xyz.none")
@OidcSecurity(claims = @Claim(key = "sub", value = LeaveOrganizationTests.HARTLIEB_SUB))
class LeaveOrganizationTests {

    static final String HARTLIEB_SUB = "00000000-0000-0000-0000-000000000003";
    static final String EMANUEL_SUB = "00000000-0000-0000-0000-000000000002";
    private static final String HARTLIEB_EMAIL = "hartlieb-reuter@xyz.none";
    private static final String EMANUEL_EMAIL = "emanuel_urban@domain.none";
    private static final String GRUENES_HERZ = "gruenes-herz-ev";
    private static final String KAELTEKRIEGER = "kaeltekrieger";
    private static final String BUEHNEFREI = "buehnefrei-ev";

    @Inject
    Flyway flyway;

    @Inject
    TestdataBootstrapper testdataBootstrapper;

    @Inject
    MemberRepository memberRepository;

    @Inject
    OrganizationRepository organizationRepository;

    @Inject
    BommelRepository bommelRepository;

    @Inject
    OrganizationMemberService organizationMemberService;

    @InjectSpy
    KeycloakIdentityProvisioningService identityProvisioning;

    private long hartlieb;
    private long gruenesHerzBommel;
    private long kaeltekriegerBommel;

    @BeforeEach
    void setUp() {
        flyway.clean();
        flyway.migrate();
        testdataBootstrapper.loadTestdata();

        QuarkusTransaction.requiringNew().run(() -> {
            Organization gruenesHerz = organizationRepository.findBySlug(GRUENES_HERZ);
            Organization kaeltekrieger = organizationRepository.findBySlug(KAELTEKRIEGER);
            Member member = memberRepository.findByEmail(HARTLIEB_EMAIL);
            member.addOrganization(kaeltekrieger, Role.VIEWER);

            Bommel ownChild = firstChild(gruenesHerz.getRootBommel());
            Bommel otherChild = firstChild(kaeltekrieger.getRootBommel());
            ownChild.setResponsibleMember(member);
            otherChild.setResponsibleMember(member);

            hartlieb = member.id;
            gruenesHerzBommel = ownChild.id;
            kaeltekriegerBommel = otherChild.id;
        });
    }

    @Test
    @DisplayName("leaving one of two organizations ends that membership only, the person stays")
    void leavesOneOfTwoOrganizations() {
        given().when()
                .delete("/member/me/organizations/" + KAELTEKRIEGER)
                .then()
                .statusCode(204);

        QuarkusTransaction.requiringNew().run(() -> {
            Member member = memberRepository.findById(hartlieb);
            assertNotNull(member);
            assertTrue(member.membershipIn(organizationRepository.findBySlug(KAELTEKRIEGER)).isEmpty());
            assertEquals(Role.TREASURER,
                    member.getRole(organizationRepository.findBySlug(GRUENES_HERZ)).orElseThrow());
        });
        assertNull(responsibleMemberId(kaeltekriegerBommel));
        assertEquals(hartlieb, responsibleMemberId(gruenesHerzBommel));

        given().when()
                .get("/member/me/organizations")
                .then()
                .statusCode(200)
                .body("slug", contains(GRUENES_HERZ));
    }

    @Test
    @DisplayName("leaving the organization the request acts in works the same, as the SPA always sends the prefix")
    void leavesTheOrganizationOfThePathPrefix() {
        given().when()
                .delete(RequestedOrganization.PREFIX + KAELTEKRIEGER + "/member/me/organizations/" + KAELTEKRIEGER)
                .then()
                .statusCode(204);

        QuarkusTransaction.requiringNew()
                .run(() -> assertTrue(memberRepository.findById(hartlieb)
                        .membershipIn(organizationRepository.findBySlug(KAELTEKRIEGER))
                        .isEmpty()));
    }

    @Test
    @DisplayName("leaving the last organization deletes the person, while their identity provider account stays")
    void leavingTheLastOrganizationDeletesThePerson() {
        given().when().delete("/member/me/organizations/" + KAELTEKRIEGER).then().statusCode(204);

        given().when()
                .delete("/member/me/organizations/" + GRUENES_HERZ)
                .then()
                .statusCode(204);

        assertNull(QuarkusTransaction.requiringNew().call(() -> memberRepository.findById(hartlieb)));
        assertNull(responsibleMemberId(gruenesHerzBommel));
        verify(identityProvisioning, never()).deleteUser(any());
        verify(identityProvisioning, never()).deleteUnusedUser(any());
    }

    @Test
    @TestSecurity(user = EMANUEL_EMAIL)
    @OidcSecurity(claims = @Claim(key = "sub", value = EMANUEL_SUB))
    @DisplayName("the last owner cannot leave")
    void lastOwnerCannotLeave() {
        given().when()
                .delete("/member/me/organizations/" + GRUENES_HERZ)
                .then()
                .statusCode(409)
                .body("code", is("LAST_OWNER"));

        QuarkusTransaction.requiringNew()
                .run(() -> assertEquals(Role.OWNER, memberRepository.findByEmail(EMANUEL_EMAIL)
                        .getRole(organizationRepository.findBySlug(GRUENES_HERZ))
                        .orElseThrow()));
    }

    @Test
    @TestSecurity(user = EMANUEL_EMAIL)
    @OidcSecurity(claims = @Claim(key = "sub", value = EMANUEL_SUB))
    @DisplayName("an owner can leave while another owner stays")
    void ownerLeavesWhenAnotherOwnerStays() {
        QuarkusTransaction.requiringNew()
                .run(() -> memberRepository.findById(hartlieb)
                        .changeRole(organizationRepository.findBySlug(GRUENES_HERZ), Role.OWNER));

        given().when()
                .delete("/member/me/organizations/" + GRUENES_HERZ)
                .then()
                .statusCode(204);

        assertNull(QuarkusTransaction.requiringNew().call(() -> memberRepository.findByEmail(EMANUEL_EMAIL)));
    }

    @Test
    @DisplayName("an organization without a membership answers 404, known or not")
    void foreignOrUnknownOrganizationIsNotFound() {
        given().when()
                .delete("/member/me/organizations/" + BUEHNEFREI)
                .then()
                .statusCode(404);
        given().when()
                .delete("/member/me/organizations/gibt-es-nicht")
                .then()
                .statusCode(404);

        QuarkusTransaction.requiringNew()
                .run(() -> assertEquals(2, memberRepository.findById(hartlieb).getMemberships().size()));
    }

    @Test
    @DisplayName("the role of the leaving member is read under the lock, not from the member loaded before")
    void leaveReadsTheRoleAsStoredUnderTheLock() {
        // Loaded while still a treasurer, like the member of a request that started just before the change below.
        Member stale = QuarkusTransaction.requiringNew().call(() -> {
            Member member = memberRepository.findById(hartlieb);
            member.getMemberships().forEach(membership -> membership.getOrganization().getId());
            return member;
        });
        // Meanwhile Emanuel made Hartlieb the owner and stepped down, so Hartlieb is the last owner.
        QuarkusTransaction.requiringNew().run(() -> {
            Organization gruenesHerz = organizationRepository.findBySlug(GRUENES_HERZ);
            memberRepository.findById(hartlieb).changeRole(gruenesHerz, Role.OWNER);
            memberRepository.findByEmail(EMANUEL_EMAIL).changeRole(gruenesHerz, Role.TREASURER);
        });

        ClientErrorException conflict = assertThrows(ClientErrorException.class,
                () -> organizationMemberService.leaveOrganization(stale, GRUENES_HERZ));

        assertEquals(409, conflict.getResponse().getStatus());
        QuarkusTransaction.requiringNew()
                .run(() -> assertEquals(Role.OWNER, memberRepository.findById(hartlieb)
                        .getRole(organizationRepository.findBySlug(GRUENES_HERZ))
                        .orElseThrow()));
    }

    @Test
    @DisplayName("removing a member reads their role under the lock too, so the board cannot remove a new owner")
    void removeReadsTheRoleAsStoredUnderTheLock() {
        QuarkusTransaction.requiringNew()
                .run(() -> memberRepository.findByEmail("elgard-nicklas@trashmail.none")
                        .changeRole(organizationRepository.findBySlug(GRUENES_HERZ), Role.ADMIN));

        assertThrows(ForbiddenException.class, () -> QuarkusTransaction.requiringNew().run(() -> {
            Organization gruenesHerz = organizationRepository.findBySlug(GRUENES_HERZ);
            Member board = memberRepository.findByEmail("elgard-nicklas@trashmail.none");
            // Loaded into this transaction while still a treasurer...
            memberRepository.findById(hartlieb).getMemberships().size();
            // ...and made an owner by Emanuel right after.
            QuarkusTransaction.requiringNew()
                    .run(() -> memberRepository.findById(hartlieb)
                            .changeRole(organizationRepository.findBySlug(GRUENES_HERZ), Role.OWNER));

            organizationMemberService.removeMember(gruenesHerz, hartlieb, board);
        }));

        QuarkusTransaction.requiringNew()
                .run(() -> assertEquals(Role.OWNER, memberRepository.findById(hartlieb)
                        .getRole(organizationRepository.findBySlug(GRUENES_HERZ))
                        .orElseThrow()));
    }

    private Bommel firstChild(Bommel parent) {
        return bommelRepository.find("parent.id = ?1 order by id", parent.id).firstResult();
    }

    private Long responsibleMemberId(long bommelId) {
        return QuarkusTransaction.requiringNew().call(() -> {
            Member member = bommelRepository.findById(bommelId).getResponsibleMember();
            return member == null ? null : member.id;
        });
    }
}
