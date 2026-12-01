package app.hopps.organization.service;

import app.hopps.bommel.domain.Bommel;
import app.hopps.bommel.repository.BommelRepository;
import app.hopps.member.domain.Member;
import app.hopps.member.domain.Role;
import app.hopps.member.repository.MemberRepository;
import app.hopps.organization.domain.Organization;
import app.hopps.organization.repository.OrganizationRepository;
import app.hopps.shared.bootstrap.TestdataBootstrapper;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * A member who leaves an organization is no longer responsible for any of its bommels, also when they stay in another
 * organization. Their bommels there keep them.
 * <p>
 * Hartlieb belongs to gruenes-herz-ev (owner Emanuel) and, for these tests, to kaeltekrieger too.
 */
@QuarkusTest
class RemoveMemberResponsibilityTest {

    private static final String GRUENES_HERZ = "gruenes-herz-ev";
    private static final String KAELTEKRIEGER = "kaeltekrieger";
    private static final String OWNER_EMAIL = "emanuel_urban@domain.none";
    private static final String LEAVING_EMAIL = "hartlieb-reuter@xyz.none";

    @Inject
    Flyway flyway;

    @Inject
    TestdataBootstrapper testdataBootstrapper;

    @Inject
    OrganizationMemberService organizationMemberService;

    @Inject
    OrganizationRepository organizationRepository;

    @Inject
    BommelRepository bommelRepository;

    @Inject
    MemberRepository memberRepository;

    private long leavingMember;
    private long gruenesHerzBommel;
    private long gruenesHerzRoot;
    private long kaeltekriegerBommel;

    @BeforeEach
    void setUp() {
        flyway.clean();
        flyway.migrate();
        testdataBootstrapper.loadTestdata();

        QuarkusTransaction.requiringNew().run(() -> {
            Organization gruenesHerz = organizationRepository.findBySlug(GRUENES_HERZ);
            Organization kaeltekrieger = organizationRepository.findBySlug(KAELTEKRIEGER);
            Member member = memberRepository.findByEmail(LEAVING_EMAIL);
            member.addOrganization(kaeltekrieger, Role.VIEWER);

            Bommel ownRoot = gruenesHerz.getRootBommel();
            Bommel ownChild = firstChild(ownRoot);
            Bommel foreignChild = firstChild(kaeltekrieger.getRootBommel());
            ownRoot.setResponsibleMember(member);
            ownChild.setResponsibleMember(member);
            foreignChild.setResponsibleMember(member);

            leavingMember = member.id;
            gruenesHerzRoot = ownRoot.id;
            gruenesHerzBommel = ownChild.id;
            kaeltekriegerBommel = foreignChild.id;
        });
    }

    @Test
    void leavingOneOrganizationClearsTheResponsibilityOnlyThere() {
        removeFromGruenesHerz();

        assertNull(responsibleMemberId(gruenesHerzRoot));
        assertNull(responsibleMemberId(gruenesHerzBommel));
        assertEquals(leavingMember, responsibleMemberId(kaeltekriegerBommel));
    }

    @Test
    void leavingTheLastOrganizationStillClearsTheResponsibility() {
        QuarkusTransaction.requiringNew().run(() -> {
            Member member = memberRepository.findById(leavingMember);
            member.removeOrganization(organizationRepository.findBySlug(KAELTEKRIEGER));
            bommelRepository.findById(kaeltekriegerBommel).setResponsibleMember(null);
        });

        removeFromGruenesHerz();

        assertNull(responsibleMemberId(gruenesHerzRoot));
        assertNull(responsibleMemberId(gruenesHerzBommel));
        assertNull(QuarkusTransaction.requiringNew().call(() -> memberRepository.findById(leavingMember)));
    }

    private void removeFromGruenesHerz() {
        QuarkusTransaction.requiringNew()
                .run(() -> organizationMemberService.removeMember(
                        organizationRepository.findBySlug(GRUENES_HERZ), leavingMember,
                        memberRepository.findByEmail(OWNER_EMAIL)));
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
