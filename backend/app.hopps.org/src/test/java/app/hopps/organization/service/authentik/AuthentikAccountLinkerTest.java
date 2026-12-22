package app.hopps.organization.service.authentik;

import app.hopps.member.domain.Member;
import app.hopps.member.domain.MemberOrganization;
import app.hopps.member.domain.MemberStatus;
import app.hopps.member.domain.Role;
import app.hopps.member.repository.MemberRepository;
import app.hopps.organization.domain.Organization;
import app.hopps.organization.repository.OrganizationRepository;
import app.hopps.organization.service.PersistMemberDelegate;
import app.hopps.shared.tenancy.TenancyService;
import jakarta.persistence.LockModeType;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthentikAccountLinkerTest {

    private static final String SUB = "uuid-7";
    private static final String EMAIL = "kim@musterverein.test";

    AuthentikSettings settings;
    MemberRepository memberRepository;
    OrganizationRepository organizationRepository;
    PersistMemberDelegate persistMemberDelegate;
    TenancyService tenancyService;
    AuthentikAccountLinker linker;
    Organization organization;

    @BeforeEach
    void setUp() {
        settings = new AuthentikSettings();
        settings.provider = "authentik";
        settings.provisioning = "external";
        settings.apiToken = Optional.empty();
        settings.ownerGroup = Optional.of("hopps-owners");
        settings.adminGroup = Optional.of("hopps-admins");
        settings.treasurerGroup = Optional.of("hopps-treasurers");
        settings.viewerGroup = Optional.of("hopps-readers");

        memberRepository = mock(MemberRepository.class);
        organizationRepository = mock(OrganizationRepository.class);
        persistMemberDelegate = mock(PersistMemberDelegate.class);
        tenancyService = mock(TenancyService.class);

        linker = new AuthentikAccountLinker();
        linker.settings = settings;
        linker.memberRepository = memberRepository;
        linker.organizationRepository = organizationRepository;
        linker.persistMemberDelegate = persistMemberDelegate;
        linker.tenancyService = tenancyService;

        organization = new Organization();
        organization.setId(1L);
        organization.setSlug("musterverein-ev");
        when(tenancyService.singleOrganization()).thenReturn(Optional.of(organization));
    }

    @Test
    void theFirstLoginLinksThePendingInvitation() {
        Member invited = member(null);
        when(memberRepository.findByEmailIgnoreCase(EMAIL)).thenReturn(invited);
        when(memberRepository.findById(invited.id, LockModeType.PESSIMISTIC_WRITE)).thenReturn(invited);

        linker.sync(token(true, Set.of()), SUB);

        assertEquals(SUB, invited.getKeycloakId());
    }

    @Test
    void anUnverifiedEmailLinksNothing() {
        Member invited = member(null);
        when(memberRepository.findByEmailIgnoreCase(EMAIL)).thenReturn(invited);

        linker.sync(token(false, Set.of("hopps-admins")), SUB);

        assertNull(invited.getKeycloakId());
        verify(memberRepository, never()).persist(any(Member.class));
    }

    @Test
    void anUnverifiedEmailCountsWhenTheOperatorTrustsIt() {
        settings.trustUnverifiedEmail = true;
        Member invited = member(null);
        when(memberRepository.findByEmailIgnoreCase(EMAIL)).thenReturn(invited);
        when(memberRepository.findById(invited.id, LockModeType.PESSIMISTIC_WRITE)).thenReturn(invited);

        linker.sync(token(false, Set.of()), SUB);

        assertEquals(SUB, invited.getKeycloakId());
    }

    @Test
    void aMemberOfAnotherAccountIsNotTakenOver() {
        Member other = member("uuid-other");
        when(memberRepository.findByEmailIgnoreCase(EMAIL)).thenReturn(other);

        linker.sync(token(true, Set.of("hopps-admins")), SUB);

        assertEquals("uuid-other", other.getKeycloakId());
        verify(memberRepository, never()).persist(any(Member.class));
        assertTrue(other.getMemberships().isEmpty());
    }

    @Test
    void aMappedGroupBringsANewPersonIn() {
        linker.sync(token(true, Set.of("staff", "hopps-treasurers")), SUB);

        ArgumentCaptor<Member> created = ArgumentCaptor.forClass(Member.class);
        verify(memberRepository).persist(created.capture());
        Member member = created.getValue();
        assertEquals(SUB, member.getKeycloakId());
        assertEquals(EMAIL, member.getEmail());
        assertEquals("Kim", member.getFirstName());
        assertEquals("Rakete", member.getLastName());
        assertEquals(MemberStatus.ACTIVE, member.getStatus());
        MemberOrganization membership = member.membershipIn(organization).orElseThrow();
        assertEquals(Role.TREASURER, membership.getRole());
        assertTrue(membership.isRoleFromIdentityProvider());
        assertEquals(organization, member.getLastOrganization());
    }

    @Test
    void withoutAMappedGroupNobodyIsCreated() {
        linker.sync(token(true, Set.of("staff")), SUB);

        verify(memberRepository, never()).persist(any(Member.class));
    }

    @Test
    void theRoleFollowsTheGroups() {
        Member member = member(SUB);
        member.addOrganization(organization, Role.VIEWER).setRoleFromIdentityProvider(true);
        when(memberRepository.findByKeycloakId(SUB)).thenReturn(member);

        linker.sync(token(true, Set.of("hopps-admins", "hopps-readers")), SUB);

        assertEquals(Optional.of(Role.ADMIN), member.getRole(organization));
    }

    @Test
    void leavingAllGroupsEndsTheMembership() {
        Member member = member(SUB);
        member.addOrganization(organization, Role.ADMIN).setRoleFromIdentityProvider(true);
        when(memberRepository.findByKeycloakId(SUB)).thenReturn(member);

        linker.sync(token(true, Set.of()), SUB);

        verify(persistMemberDelegate).removeMembership(member.id, organization);
    }

    @Test
    void theLastOwnerStaysWhenLeavingTheOwnerGroup() {
        Member member = member(SUB);
        member.addOrganization(organization, Role.OWNER).setRoleFromIdentityProvider(true);
        when(memberRepository.findByKeycloakId(SUB)).thenReturn(member);
        when(organizationRepository.countOwnersExcept(organization, member)).thenReturn(0L);

        linker.sync(token(true, Set.of("hopps-readers")), SUB);

        assertEquals(Optional.of(Role.OWNER), member.getRole(organization));
        verify(persistMemberDelegate, never()).removeMembership(any(), any());
    }

    @Test
    void anOwnerWithAnotherOwnerBesidesStepsDown() {
        Member member = member(SUB);
        member.addOrganization(organization, Role.OWNER).setRoleFromIdentityProvider(true);
        when(memberRepository.findByKeycloakId(SUB)).thenReturn(member);
        when(organizationRepository.countOwnersExcept(organization, member)).thenReturn(1L);

        linker.sync(token(true, Set.of("hopps-readers")), SUB);

        assertEquals(Optional.of(Role.VIEWER), member.getRole(organization));
    }

    @Test
    void aRoleGivenInHoppsIsLeftAlone() {
        Member member = member(SUB);
        member.addOrganization(organization, Role.TREASURER);
        when(memberRepository.findByKeycloakId(SUB)).thenReturn(member);

        linker.sync(token(true, Set.of()), SUB);
        linker.sync(token(true, Set.of("hopps-owners")), SUB);

        assertEquals(Optional.of(Role.TREASURER), member.getRole(organization));
        assertFalse(member.membershipIn(organization).orElseThrow().isRoleFromIdentityProvider());
        verify(persistMemberDelegate, never()).removeMembership(any(), any());
    }

    @Test
    void withSeveralOrganizationsGroupsGiveNoRole() {
        when(tenancyService.singleOrganization()).thenReturn(Optional.empty());

        linker.sync(token(true, Set.of("hopps-admins")), SUB);

        verify(memberRepository, never()).persist(any(Member.class));
    }

    @Test
    void managedAccountsAreNotLinkedByEmail() {
        settings.provisioning = "managed";
        settings.ownerGroup = Optional.empty();
        settings.adminGroup = Optional.empty();
        settings.treasurerGroup = Optional.empty();
        settings.viewerGroup = Optional.empty();

        assertFalse(linker.isActive());
    }

    private static Member member(String keycloakId) {
        Member member = new Member();
        member.id = 15L;
        member.setEmail(EMAIL);
        member.setFirstName("Kim");
        member.setLastName("Rakete");
        member.setKeycloakId(keycloakId);
        return member;
    }

    private static JsonWebToken token(boolean emailVerified, Set<String> groups) {
        Map<String, Object> claims = Map.of(
                "email", "Kim@Musterverein.test",
                "email_verified", emailVerified,
                "given_name", "Kim",
                "family_name", "Rakete");
        JsonWebToken token = mock(JsonWebToken.class);
        when(token.getSubject()).thenReturn(SUB);
        when(token.getGroups()).thenReturn(groups);
        when(token.getClaim(any(String.class))).thenAnswer(call -> claims.get(call.getArgument(0, String.class)));
        return token;
    }
}
