package app.hopps.organization.service;

import app.hopps.member.domain.Member;
import app.hopps.member.domain.MemberOrganization;
import app.hopps.member.domain.MemberStatus;
import app.hopps.member.domain.Role;
import app.hopps.member.repository.MemberRepository;
import app.hopps.organization.domain.Organization;
import app.hopps.organization.domain.OrganizationType;
import app.hopps.organization.model.MemberUpdateInput;
import app.hopps.organization.repository.OrganizationRepository;
import app.hopps.shared.tenancy.TenancyService;
import app.hopps.shared.validation.NonUniqueConstraintViolation;
import app.hopps.verband.repository.VerbandManagerRepository;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import jakarta.validation.ConstraintViolationException;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.ClientErrorException;
import jakarta.ws.rs.ForbiddenException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@QuarkusTest
class OrganizationMemberServiceTest {

    private static final String KEYCLOAK_ID = "11111111-2222-3333-4444-555555555555";

    @Inject
    OrganizationMemberService organizationMemberService;

    @InjectMock
    IdentityProvisioningService identityProvisioningService;

    @InjectMock
    PersistMemberDelegate persistenceDelegate;

    @InjectMock
    MemberRepository memberRepository;

    @InjectMock
    OrganizationRepository organizationRepository;

    @InjectMock
    MembershipNotifier membershipNotifier;

    @InjectMock
    TenancyService tenancyService;

    @InjectMock
    VerbandManagerRepository verbandManagerRepository;

    private Organization testOrganization;
    private Member testMember;
    private Member owner;

    @BeforeEach
    void setUp() {
        testOrganization = new Organization();
        testOrganization.setName("Test Organization");
        testOrganization.setSlug("test-org");
        testOrganization.setType(OrganizationType.EINGETRAGENER_VEREIN);
        testOrganization.setId(1L);

        testMember = new Member();
        testMember.setEmail("invited@example.com");
        testMember.setFirstName("Invited");
        testMember.setLastName("Person");

        owner = new Member();
        owner.setEmail("owner@example.com");
        owner.setFirstName("Owning");
        owner.setLastName("Person");
        owner.addOrganization(testOrganization, Role.OWNER);

        when(memberRepository.findByEmail(anyString())).thenReturn(null);
        // Another owner exists, unless a test says otherwise.
        when(organizationRepository.countOwnersExcept(any(), any())).thenReturn(1L);
        // The role as stored is the one the member holds here, unless a test says otherwise.
        when(organizationRepository.storedRoleOf(any(), any()))
                .thenAnswer(invocation -> invocation.<Member> getArgument(1).getRole(invocation.getArgument(0)));
    }

    /** Stands in for the real invitation, which sets these two fields on the member it is given. */
    private void stubSuccessfulInvite(boolean userCreated) {
        doAnswer(invocation -> {
            Member member = invocation.getArgument(0);
            member.setKeycloakId(KEYCLOAK_ID);
            member.setStatus(MemberStatus.INVITED);
            return InvitationResult.emailed(userCreated);
        }).when(identityProvisioningService).inviteMember(any(), anyString());
    }

    @Test
    @DisplayName("should provision an account and persist the member")
    void shouldAddMember() {
        stubSuccessfulInvite(true);
        doNothing().when(persistenceDelegate).persistMember(any(), any(), any(), anyBoolean());

        Member added = organizationMemberService.addMember(testOrganization, testMember, Role.TREASURER, owner);

        assertEquals(MemberStatus.INVITED, added.getStatus());
        assertEquals(KEYCLOAK_ID, added.getKeycloakId());
        verify(persistenceDelegate, times(1)).persistMember(testMember, testOrganization, Role.TREASURER, true);
        verify(identityProvisioningService, never()).deleteUser(anyString());
    }

    @Test
    @DisplayName("should not hand the inviting admin a set-password link while there can be several organizations")
    void shouldWithholdTheSetupLinkWithSeveralOrganizations() {
        stubInviteWithSetupLinkOnly();

        Member added = organizationMemberService.addMember(testOrganization, testMember, Role.TREASURER, owner);

        assertEquals(null, added.getSetupLink());
        assertEquals(MemberStatus.INVITATION_FAILED, added.getStatus());
    }

    @Test
    @DisplayName("should hand the inviting admin the set-password link when the installation has one organization")
    void shouldHandOutTheSetupLinkWithOneOrganization() {
        when(tenancyService.isSingle()).thenReturn(true);
        stubInviteWithSetupLinkOnly();

        Member added = organizationMemberService.addMember(testOrganization, testMember, Role.TREASURER, owner);

        assertEquals("https://idp.example/set-password", added.getSetupLink());
    }

    /** Authentik without an email stage: a new account, nothing emailed, a set-password link instead. */
    private void stubInviteWithSetupLinkOnly() {
        doAnswer(invocation -> {
            Member member = invocation.getArgument(0);
            member.setKeycloakId(KEYCLOAK_ID);
            member.setStatus(MemberStatus.INVITATION_FAILED);
            member.setSetupLink("https://idp.example/set-password");
            return InvitationResult.emailed(true);
        }).when(identityProvisioningService).inviteMember(any(), anyString());
    }

    @Test
    @DisplayName("should remove the identity provider account again when persisting the member fails")
    void shouldRollBackKeycloakUserOnPersistenceFailure() {
        stubSuccessfulInvite(true);
        doThrow(new IllegalStateException("database is down")).when(persistenceDelegate)
                .persistMember(any(), any(), any(), anyBoolean());

        assertThrows(IllegalStateException.class,
                () -> organizationMemberService.addMember(testOrganization, testMember, Role.ADMIN, owner));

        // Only while unused: a concurrent request may have linked it to someone who set a password since.
        verify(identityProvisioningService, times(1)).deleteUnusedUser(KEYCLOAK_ID);
        verify(identityProvisioningService, never()).deleteUser(anyString());
    }

    @Test
    @DisplayName("should keep a pre-existing identity provider account when persisting the member fails")
    void shouldNotDeleteLinkedAccountOnPersistenceFailure() {
        // The account belonged to someone before this request — it must survive our failure.
        stubSuccessfulInvite(false);
        doThrow(new IllegalStateException("database is down")).when(persistenceDelegate)
                .persistMember(any(), any(), any(), anyBoolean());

        assertThrows(IllegalStateException.class,
                () -> organizationMemberService.addMember(testOrganization, testMember, Role.ADMIN, owner));

        verify(identityProvisioningService, never()).deleteUser(anyString());
        verify(identityProvisioningService, never()).deleteUnusedUser(anyString());
    }

    @Test
    @DisplayName("should reject someone who already belongs to the organization before touching anything")
    void shouldRejectExistingMemberOfTheOrganization() {
        Member existing = new Member();
        existing.setEmail("invited@example.com");
        existing.addOrganization(testOrganization, Role.VIEWER);
        when(memberRepository.findByEmailIgnoreCase(eq("invited@example.com"))).thenReturn(existing);

        assertThrows(AlreadyMemberException.class,
                () -> organizationMemberService.addMember(testOrganization, testMember, Role.ADMIN, owner));

        verify(identityProvisioningService, never()).inviteMember(any(), anyString());
        verify(persistenceDelegate, never()).persistMember(any(), any(), any(), anyBoolean());
        verify(persistenceDelegate, never()).addMembership(any(), any(), any(), any(), any(), any(), any(), any(),
                anyBoolean());
        verify(membershipNotifier, never()).notifyAddedToOrganization(any(), any(), any(), any());
    }

    @Test
    @DisplayName("should add someone with an account elsewhere without touching the identity provider")
    void shouldAddExistingAccount() {
        Member existing = existingAccount();
        when(memberRepository.findByEmailIgnoreCase(eq("invited@example.com"))).thenReturn(existing);
        when(persistenceDelegate.addMembership(any(), any(), any(), any(), any(), any(), any(), any(), anyBoolean()))
                .thenReturn(existing);
        when(membershipNotifier.notifyAddedToOrganization(any(), any(), any(), any())).thenReturn(true);

        Member added = organizationMemberService.addMember(testOrganization, testMember, Role.TREASURER, owner);

        assertEquals(existing, added);
        verify(persistenceDelegate).addMembership(existing.id, "invited@example.com", testOrganization, Role.TREASURER,
                "Invited", "Person",
                MemberStatus.INVITED, null, false);
        verify(membershipNotifier).notifyAddedToOrganization(existing, testOrganization, Role.TREASURER, owner);
        verify(persistenceDelegate, never()).markInvitationFailed(any(), any());
        verify(identityProvisioningService, never()).inviteMember(any(), anyString());
        verify(persistenceDelegate, never()).persistMember(any(), any(), any(), anyBoolean());
    }

    @Test
    @DisplayName("should mark the new membership as failed when the notice cannot be sent")
    void shouldMarkExistingAccountFailedWhenNoticeFails() {
        Member existing = existingAccount();
        when(memberRepository.findByEmailIgnoreCase(eq("invited@example.com"))).thenReturn(existing);
        when(persistenceDelegate.addMembership(any(), any(), any(), any(), any(), any(), any(), any(), anyBoolean()))
                .thenAnswer(invocation -> {
                    existing.addOrganization(testOrganization, Role.TREASURER).setStatus(MemberStatus.INVITED);
                    return existing;
                });
        when(membershipNotifier.notifyAddedToOrganization(any(), any(), any(), any())).thenReturn(false);

        Member added = organizationMemberService.addMember(testOrganization, testMember, Role.TREASURER, owner);

        verify(persistenceDelegate).markInvitationFailed(existing.id, testOrganization);
        assertEquals(MemberStatus.INVITATION_FAILED, added.membershipIn(testOrganization).orElseThrow().getStatus());
        // The account itself is untouched.
        assertEquals(MemberStatus.ACTIVE, added.getStatus());
    }

    @Test
    @DisplayName("should send the identity provider's invitation again to an account that was never used")
    void shouldReinviteAccountThatWasNeverUsed() {
        Member existing = existingAccount();
        existing.setStatus(MemberStatus.INVITED);
        when(memberRepository.findByEmailIgnoreCase(eq("invited@example.com"))).thenReturn(existing);
        doAnswer(invocation -> {
            Member standIn = invocation.getArgument(0);
            standIn.setKeycloakId(KEYCLOAK_ID);
            standIn.setStatus(MemberStatus.INVITATION_FAILED);
            standIn.setSetupLink("https://idp.example/set-password");
            return InvitationResult.emailed(false);
        }).when(identityProvisioningService).inviteMember(any(), anyString());
        when(persistenceDelegate.addMembership(any(), any(), any(), any(), any(), any(), any(), any(), anyBoolean()))
                .thenReturn(existing);

        Member added = organizationMemberService.addMember(testOrganization, testMember, Role.TREASURER, owner);

        verify(identityProvisioningService).inviteMember(
                argThat(standIn -> standIn != existing && "invited@example.com".equals(standIn.getEmail())),
                anyString());
        verify(persistenceDelegate).addMembership(existing.id, "invited@example.com", testOrganization, Role.TREASURER,
                "Invited", "Person",
                MemberStatus.INVITATION_FAILED, null, false);
        verify(membershipNotifier, never()).notifyAddedToOrganization(any(), any(), any(), any());
        verify(persistenceDelegate, never()).markInvitationFailed(any(), any());
        // Never handed out: the account belongs to a person who may be invited elsewhere.
        assertEquals(null, added.getSetupLink());
        // The stored account keeps its identity and global status.
        assertEquals(KEYCLOAK_ID, existing.getKeycloakId());
        assertEquals(MemberStatus.INVITED, existing.getStatus());
    }

    @Test
    @DisplayName("should fail the invitation instead of handing out a set-password link for a person without login")
    void shouldNotHandOutASetupLinkForAPersonWithoutLogin() {
        Member existing = existingAccount();
        existing.setStatus(MemberStatus.NO_ACCESS);
        existing.setKeycloakId(null);
        when(memberRepository.findByEmailIgnoreCase(eq("invited@example.com"))).thenReturn(existing);
        // Authentik without an email stage: a new account and a link to set its password.
        doAnswer(invocation -> {
            Member standIn = invocation.getArgument(0);
            standIn.setKeycloakId(KEYCLOAK_ID);
            standIn.setStatus(MemberStatus.INVITED);
            standIn.setSetupLink("https://idp.example/set-password");
            return InvitationResult.emailed(true);
        }).when(identityProvisioningService).inviteMember(any(), anyString());
        when(persistenceDelegate.addMembership(any(), any(), any(), any(), any(), any(), any(), any(), anyBoolean()))
                .thenReturn(existing);

        Member added = organizationMemberService.addMember(testOrganization, testMember, Role.TREASURER, owner);

        verify(persistenceDelegate).addMembership(existing.id, "invited@example.com", testOrganization,
                Role.TREASURER, "Invited", "Person", MemberStatus.INVITATION_FAILED, KEYCLOAK_ID, true);
        assertEquals(null, added.getSetupLink());
    }

    @Test
    @DisplayName("should send hopps's notice to a person who never logged in when the provider linked a used account")
    void shouldNotifyAPersonWhoseLinkedAccountIsInUse() {
        Member existing = existingAccount();
        existing.setStatus(MemberStatus.INVITED);
        when(memberRepository.findByEmailIgnoreCase(eq("invited@example.com"))).thenReturn(existing);
        stubLinkedWithoutEmail();
        when(persistenceDelegate.addMembership(any(), any(), any(), any(), any(), any(), any(), any(), anyBoolean()))
                .thenReturn(existing);
        when(membershipNotifier.notifyAddedToOrganization(any(), any(), any(), any())).thenReturn(true);

        organizationMemberService.addMember(testOrganization, testMember, Role.TREASURER, owner);

        verify(persistenceDelegate).addMembership(existing.id, "invited@example.com", testOrganization,
                Role.TREASURER, "Invited", "Person", MemberStatus.INVITED, null, false);
        verify(membershipNotifier).notifyAddedToOrganization(existing, testOrganization, Role.TREASURER, owner);
        verify(persistenceDelegate, never()).markInvitationFailed(any(), any());
    }

    @Test
    @DisplayName("should mark the membership failed when the notice for a linked account in use cannot be sent")
    void shouldMarkFailedWhenTheNoticeForALinkedAccountFails() {
        Member existing = existingAccount();
        existing.setStatus(MemberStatus.INVITED);
        when(memberRepository.findByEmailIgnoreCase(eq("invited@example.com"))).thenReturn(existing);
        stubLinkedWithoutEmail();
        when(persistenceDelegate.addMembership(any(), any(), any(), any(), any(), any(), any(), any(), anyBoolean()))
                .thenReturn(existing);
        when(membershipNotifier.notifyAddedToOrganization(any(), any(), any(), any())).thenReturn(false);

        organizationMemberService.addMember(testOrganization, testMember, Role.TREASURER, owner);

        verify(persistenceDelegate).markInvitationFailed(existing.id, testOrganization);
    }

    @Test
    @DisplayName("should send hopps's notice when a new address belongs to an identity provider account in use")
    void shouldNotifyANewAddressWhoseLinkedAccountIsInUse() {
        stubLinkedWithoutEmail();
        when(membershipNotifier.notifyAddedToOrganization(any(), any(), any(), any())).thenReturn(false);

        Member added = organizationMemberService.addMember(testOrganization, testMember, Role.TREASURER, owner);

        verify(persistenceDelegate).persistMember(testMember, testOrganization, Role.TREASURER, false);
        verify(membershipNotifier).notifyAddedToOrganization(added, testOrganization, Role.TREASURER, owner);
        verify(persistenceDelegate).markInvitationFailed(added.id, testOrganization);
    }

    /** Authentik linking an account its person has logged in with before: nothing is emailed. */
    private void stubLinkedWithoutEmail() {
        doAnswer(invocation -> {
            Member member = invocation.getArgument(0);
            member.setKeycloakId(KEYCLOAK_ID);
            member.setStatus(MemberStatus.INVITED);
            return InvitationResult.linkedWithoutEmail();
        }).when(identityProvisioningService).inviteMember(any(), anyString());
    }

    @Test
    @DisplayName("should keep the account that was never used when persisting the membership fails")
    void shouldNotDeleteReinvitedAccountOnPersistenceFailure() {
        Member existing = existingAccount();
        existing.setStatus(MemberStatus.INVITATION_FAILED);
        when(memberRepository.findByEmailIgnoreCase(eq("invited@example.com"))).thenReturn(existing);
        stubSuccessfulInvite(false);
        when(persistenceDelegate.addMembership(any(), any(), any(), any(), any(), any(), any(), any(), anyBoolean()))
                .thenThrow(new IllegalStateException("database is down"));

        assertThrows(IllegalStateException.class,
                () -> organizationMemberService.addMember(testOrganization, testMember, Role.TREASURER, owner));

        verify(identityProvisioningService, never()).deleteUser(anyString());
        verify(identityProvisioningService, never()).deleteUnusedUser(anyString());
    }

    @Test
    @DisplayName("should remove an account made for a person without any login when persisting the membership fails")
    void shouldDeleteAccountMadeForPersonWithoutLoginOnPersistenceFailure() {
        Member existing = existingAccount();
        existing.setStatus(MemberStatus.NO_ACCESS);
        existing.setKeycloakId(null);
        when(memberRepository.findByEmailIgnoreCase(eq("invited@example.com"))).thenReturn(existing);
        stubSuccessfulInvite(true);
        when(persistenceDelegate.addMembership(any(), any(), any(), any(), any(), any(), any(), any(), anyBoolean()))
                .thenThrow(new IllegalStateException("database is down"));

        assertThrows(IllegalStateException.class,
                () -> organizationMemberService.addMember(testOrganization, testMember, Role.TREASURER, owner));

        // Only while unused: a concurrent request may have linked it to someone who set a password since.
        verify(identityProvisioningService).deleteUnusedUser(KEYCLOAK_ID);
        verify(identityProvisioningService, never()).deleteUser(anyString());
    }

    @Test
    @DisplayName("should hand the account made for a person without any login to the membership's transaction")
    void shouldLinkAccountMadeForPersonWithoutLogin() {
        Member existing = existingAccount();
        existing.setStatus(MemberStatus.NO_ACCESS);
        existing.setKeycloakId(null);
        when(memberRepository.findByEmailIgnoreCase(eq("invited@example.com"))).thenReturn(existing);
        stubSuccessfulInvite(true);
        when(persistenceDelegate.addMembership(any(), any(), any(), any(), any(), any(), any(), any(), anyBoolean()))
                .thenReturn(existing);

        organizationMemberService.addMember(testOrganization, testMember, Role.TREASURER, owner);

        verify(persistenceDelegate).addMembership(existing.id, "invited@example.com", testOrganization, Role.TREASURER,
                "Invited", "Person",
                MemberStatus.INVITED, KEYCLOAK_ID, true);
        verify(identityProvisioningService, never()).deleteUser(anyString());
        verify(identityProvisioningService, never()).deleteUnusedUser(anyString());
    }

    /** A person who already works in another organization. */
    private Member existingAccount() {
        Organization other = new Organization();
        other.setId(99L);
        other.setSlug("other-org");
        Member existing = new Member();
        existing.id = 42L;
        existing.setEmail("invited@example.com");
        existing.setFirstName("Account");
        existing.setLastName("Name");
        existing.setKeycloakId(KEYCLOAK_ID);
        existing.setStatus(MemberStatus.ACTIVE);
        existing.addOrganization(other, Role.ADMIN);
        return existing;
    }

    @Test
    @DisplayName("should reject an invalid member before touching the identity provider")
    void shouldRejectInvalidMember() {
        testMember.setEmail("not-an-email");

        assertThrows(ConstraintViolationException.class,
                () -> organizationMemberService.addMember(testOrganization, testMember, Role.ADMIN, owner));

        verify(identityProvisioningService, never()).inviteMember(any(), anyString());
        verify(persistenceDelegate, never()).persistMember(any(), any(), any(), anyBoolean());
    }

    @Test
    @DisplayName("should reject adding a member when the caller may not manage members")
    void shouldRejectAddMemberWithoutPermission() {
        Member nonOwner = new Member();
        nonOwner.setEmail("treasurer@example.com");
        nonOwner.setFirstName("Regular");
        nonOwner.setLastName("Treasurer");
        nonOwner.addOrganization(testOrganization, Role.TREASURER);

        assertThrows(ForbiddenException.class,
                () -> organizationMemberService.addMember(testOrganization, testMember, Role.TREASURER, nonOwner));

        verify(identityProvisioningService, never()).inviteMember(any(), anyString());
        verify(persistenceDelegate, never()).persistMember(any(), any(), any(), anyBoolean());
    }

    @Test
    @DisplayName("should give the invited person the chosen role")
    void shouldPersistTheChosenRole() {
        stubSuccessfulInvite(true);
        doNothing().when(persistenceDelegate).persistMember(any(), any(), any(), anyBoolean());

        organizationMemberService.addMember(testOrganization, testMember, Role.VIEWER, owner);

        verify(persistenceDelegate, times(1)).persistMember(eq(testMember), eq(testOrganization), eq(Role.VIEWER),
                anyBoolean());
    }

    @Test
    @DisplayName("should let an owner invite a further owner")
    void shouldLetAnOwnerInviteAnOwner() {
        stubSuccessfulInvite(true);
        doNothing().when(persistenceDelegate).persistMember(any(), any(), any(), anyBoolean());

        organizationMemberService.addMember(testOrganization, testMember, Role.OWNER, owner);

        verify(persistenceDelegate, times(1)).persistMember(eq(testMember), eq(testOrganization), eq(Role.OWNER),
                anyBoolean());
    }

    @Test
    @DisplayName("should not hand out the hidden auditor role when inviting")
    void shouldRejectInvitingAnAuditor() {
        assertThrows(BadRequestException.class,
                () -> organizationMemberService.addMember(testOrganization, testMember, Role.AUDITOR, owner));

        verify(identityProvisioningService, never()).inviteMember(any(), anyString());
    }

    @Test
    @DisplayName("should change the role of a member")
    void shouldChangeRole() {
        Member treasurer = memberWithId(2L, Role.TREASURER);
        when(memberRepository.findById(2L)).thenReturn(treasurer);

        organizationMemberService.changeRole(testOrganization, 2L, Role.ADMIN, owner);

        assertEquals(Role.ADMIN, treasurer.getRole(testOrganization).orElseThrow());
    }

    @Test
    @DisplayName("should let the board change the role of another board member")
    void shouldLetTheBoardChangeAnotherBoardMember() {
        Member board = memberWithId(2L, Role.ADMIN);
        Member otherBoard = memberWithId(3L, Role.ADMIN);
        when(memberRepository.findById(3L)).thenReturn(otherBoard);

        organizationMemberService.changeRole(testOrganization, 3L, Role.VIEWER, board);

        assertEquals(Role.VIEWER, otherBoard.getRole(testOrganization).orElseThrow());
    }

    @Test
    @DisplayName("should not let the board change the role of an owner")
    void shouldRejectTheBoardChangingTheOwner() {
        Member board = memberWithId(2L, Role.ADMIN);
        owner.id = 1L;
        when(memberRepository.findById(1L)).thenReturn(owner);

        assertThrows(ForbiddenException.class,
                () -> organizationMemberService.changeRole(testOrganization, 1L, Role.VIEWER, board));

        assertEquals(Role.OWNER, owner.getRole(testOrganization).orElseThrow());
    }

    @Test
    @DisplayName("should not hand out the hidden auditor role when changing a role")
    void shouldRejectChangingToAuditor() {
        Member treasurer = memberWithId(2L, Role.TREASURER);
        when(memberRepository.findById(2L)).thenReturn(treasurer);

        assertThrows(BadRequestException.class,
                () -> organizationMemberService.changeRole(testOrganization, 2L, Role.AUDITOR, owner));

        assertEquals(Role.TREASURER, treasurer.getRole(testOrganization).orElseThrow());
    }

    @Test
    @DisplayName("should not let anyone change their own role")
    void shouldRejectChangingOwnRole() {
        owner.id = 1L;
        when(memberRepository.findById(1L)).thenReturn(owner);

        ClientErrorException self = assertThrows(ClientErrorException.class,
                () -> organizationMemberService.changeRole(testOrganization, 1L, Role.ADMIN, owner));
        assertEquals(409, self.getResponse().getStatus());
    }

    @Test
    @DisplayName("should reject changing a role when the caller may not manage roles")
    void shouldRejectChangeRoleWithoutPermission() {
        Member treasurer = memberWithId(2L, Role.TREASURER);
        when(memberRepository.findById(3L)).thenReturn(memberWithId(3L, Role.TREASURER));

        assertThrows(ForbiddenException.class,
                () -> organizationMemberService.changeRole(testOrganization, 3L, Role.ADMIN, treasurer));
    }

    @Test
    @DisplayName("should let an owner appoint a further owner")
    void shouldLetAnOwnerAppointAnotherOwner() {
        Member board = memberWithId(2L, Role.ADMIN);
        when(memberRepository.findById(2L)).thenReturn(board);

        organizationMemberService.changeRole(testOrganization, 2L, Role.OWNER, owner);

        assertEquals(Role.OWNER, board.getRole(testOrganization).orElseThrow());
    }

    @Test
    @DisplayName("should let an owner step another owner down")
    void shouldLetAnOwnerChangeAnotherOwner() {
        Member otherOwner = memberWithId(2L, Role.OWNER);
        when(memberRepository.findById(2L)).thenReturn(otherOwner);

        organizationMemberService.changeRole(testOrganization, 2L, Role.ADMIN, owner);

        assertEquals(Role.ADMIN, otherOwner.getRole(testOrganization).orElseThrow());
    }

    @Test
    @DisplayName("should lock the organization before stepping an owner down")
    void shouldLockTheOrganizationWhenSteppingAnOwnerDown() {
        Member otherOwner = memberWithId(2L, Role.OWNER);
        when(memberRepository.findById(2L)).thenReturn(otherOwner);

        organizationMemberService.changeRole(testOrganization, 2L, Role.ADMIN, owner);

        verify(organizationRepository, times(1)).lockForOwnerChange(testOrganization);
    }

    @Test
    @DisplayName("should not step down an owner when none would be left")
    void shouldRejectSteppingDownTheLastOwner() {
        Member otherOwner = memberWithId(2L, Role.OWNER);
        when(memberRepository.findById(2L)).thenReturn(otherOwner);
        // The other owner stepped the caller down in the meantime, so nobody else is left.
        when(organizationRepository.countOwnersExcept(any(), any())).thenReturn(0L);

        ClientErrorException conflict = assertThrows(ClientErrorException.class,
                () -> organizationMemberService.changeRole(testOrganization, 2L, Role.ADMIN, owner));

        assertEquals(409, conflict.getResponse().getStatus());
        assertEquals(Role.OWNER, otherOwner.getRole(testOrganization).orElseThrow());
    }

    @Test
    @DisplayName("should not remove an owner when none would be left")
    void shouldRejectRemovingTheLastOwner() {
        Member otherOwner = memberWithId(2L, Role.OWNER);
        when(memberRepository.findById(2L)).thenReturn(otherOwner);
        when(organizationRepository.countOwnersExcept(any(), any())).thenReturn(0L);

        ClientErrorException conflict = assertThrows(ClientErrorException.class,
                () -> organizationMemberService.removeMember(testOrganization, 2L, owner));

        assertEquals(409, conflict.getResponse().getStatus());
        assertEquals(Role.OWNER, otherOwner.getRole(testOrganization).orElseThrow());
    }

    @Test
    @DisplayName("should decide on the role as stored under the lock, not as loaded before")
    void shouldDecideOnTheStoredRole() {
        Member board = memberWithId(3L, Role.ADMIN);
        Member viewer = memberWithId(2L, Role.VIEWER);
        when(memberRepository.findById(2L)).thenReturn(viewer);
        // An owner made them an owner after they were loaded.
        when(organizationRepository.storedRoleOf(testOrganization, viewer)).thenReturn(Optional.of(Role.OWNER));

        assertThrows(ForbiddenException.class,
                () -> organizationMemberService.changeRole(testOrganization, 2L, Role.TREASURER, board));

        var order = inOrder(organizationRepository);
        order.verify(organizationRepository).lockForOwnerChange(testOrganization);
        order.verify(organizationRepository).storedRoleOf(testOrganization, viewer);
        assertEquals(Role.VIEWER, viewer.getRole(testOrganization).orElseThrow());
    }

    @Test
    @DisplayName("should not let the board appoint an owner")
    void shouldRejectTheBoardAppointingAnOwner() {
        Member board = memberWithId(2L, Role.ADMIN);
        Member treasurer = memberWithId(3L, Role.TREASURER);
        when(memberRepository.findById(3L)).thenReturn(treasurer);

        assertThrows(ForbiddenException.class,
                () -> organizationMemberService.changeRole(testOrganization, 3L, Role.OWNER, board));

        assertEquals(Role.TREASURER, treasurer.getRole(testOrganization).orElseThrow());
    }

    @Test
    @DisplayName("should not let the board remove an owner")
    void shouldRejectTheBoardRemovingAnOwner() {
        Member board = memberWithId(2L, Role.ADMIN);
        owner.id = 1L;
        when(memberRepository.findById(1L)).thenReturn(owner);

        assertThrows(ForbiddenException.class,
                () -> organizationMemberService.removeMember(testOrganization, 1L, board));

        assertEquals(Role.OWNER, owner.getRole(testOrganization).orElseThrow());
    }

    @Test
    @DisplayName("should not let the board invite an owner")
    void shouldRejectTheBoardInvitingAnOwner() {
        Member board = memberWithId(2L, Role.ADMIN);

        assertThrows(ForbiddenException.class,
                () -> organizationMemberService.addMember(testOrganization, testMember, Role.OWNER, board));

        verify(identityProvisioningService, never()).inviteMember(any(), anyString());
    }

    @Test
    @DisplayName("should not let an owner remove themselves, so the last owner stays")
    void shouldRejectRemovingOneself() {
        owner.id = 1L;
        when(memberRepository.findById(1L)).thenReturn(owner);

        ClientErrorException self = assertThrows(ClientErrorException.class,
                () -> organizationMemberService.removeMember(testOrganization, 1L, owner));

        assertEquals(409, self.getResponse().getStatus());
    }

    @Test
    @DisplayName("should correct the name of a member")
    void shouldCorrectName() {
        Member active = memberWithId(2L, Role.ADMIN);
        active.setStatus(MemberStatus.ACTIVE);
        when(memberRepository.findById(2L)).thenReturn(active);
        when(persistenceDelegate.correctName(any(), any(), any(), any(), anyBoolean())).thenReturn(active);

        organizationMemberService.updateMember(testOrganization, 2L,
                new MemberUpdateInput(" Kim ", "Rakete", null), owner);

        verify(persistenceDelegate).correctName(2L, testOrganization, "Kim", "Rakete", false);
        verify(identityProvisioningService, never()).inviteMember(any(), anyString());
    }

    @Test
    @DisplayName("should let the person's name be corrected with a single organization only")
    void shouldLetThePersonBeRenamedWithASingleOrganization() {
        Member active = memberWithId(2L, Role.ADMIN);
        active.setStatus(MemberStatus.ACTIVE);
        when(memberRepository.findById(2L)).thenReturn(active);
        when(persistenceDelegate.correctName(any(), any(), any(), any(), anyBoolean())).thenReturn(active);
        when(tenancyService.isSingle()).thenReturn(true);

        organizationMemberService.updateMember(testOrganization, 2L, new MemberUpdateInput("Kim", null, null), owner);

        verify(persistenceDelegate).correctName(2L, testOrganization, "Kim", null, true);
    }

    @Test
    @DisplayName("should refuse to correct the caller's own address, which would withdraw their own invitation")
    void shouldRefuseToCorrectTheOwnAddress() {
        Member self = invitedOnlyHere(2L, Role.OWNER, true);
        when(memberRepository.findById(2L)).thenReturn(self);

        ClientErrorException e = assertThrows(ClientErrorException.class,
                () -> organizationMemberService.updateMember(testOrganization, 2L,
                        new MemberUpdateInput(null, null, "right@example.com"), self));

        assertEquals(409, e.getResponse().getStatus());
        verify(identityProvisioningService, never()).inviteMember(any(), anyString());
        verify(persistenceDelegate, never()).withdrawInvitation(any(), any());
    }

    @Test
    @DisplayName("should keep the account of an invited person who also manages an association when the email is corrected")
    void shouldKeepTheAccountOfAnInvitedManager() {
        Member invited = invitedOnlyHere(2L, Role.ADMIN, true);
        invited.setKeycloakId("old-account");
        when(memberRepository.findById(2L)).thenReturn(invited);
        when(verbandManagerRepository.isManagerAnywhere(2L)).thenReturn(true);
        stubSuccessfulInvite(true);

        organizationMemberService.updateMember(testOrganization, 2L,
                new MemberUpdateInput(null, null, "right@example.com"), owner);

        verify(persistenceDelegate).withdrawInvitation(2L, testOrganization);
        verify(identityProvisioningService, never()).deleteUnusedUser("old-account");
    }

    @Test
    @DisplayName("should invite a corrected email anew and withdraw the old invitation")
    void shouldInviteACorrectedEmailAnewForAPersonOwnedByTheInvitation() {
        Member invited = invitedOnlyHere(2L, Role.ADMIN, true);
        invited.setKeycloakId("old-account");
        when(memberRepository.findById(2L)).thenReturn(invited);
        stubSuccessfulInvite(true);

        Member updated = organizationMemberService.updateMember(testOrganization, 2L,
                new MemberUpdateInput(null, null, "right@example.com"), owner);

        assertTrue(updated != invited);
        assertEquals("right@example.com", updated.getEmail());
        assertEquals(KEYCLOAK_ID, updated.getKeycloakId());
        assertEquals(MemberStatus.INVITED, updated.getStatus());
        // The invitation goes out under the name it was sent to, not the account's.
        verify(identityProvisioningService).inviteMember(
                argThat(member -> "Invited-First".equals(member.getFirstName())), anyString());
        verify(persistenceDelegate).persistMember(updated, testOrganization, Role.ADMIN, true);
        verify(persistenceDelegate).withdrawInvitation(2L, testOrganization);
        // Withdrawing deletes the person and, after commit, the account hopps created (PersistMemberDelegate).
        verify(identityProvisioningService, never()).deleteUnusedUser("old-account");
    }

    @Test
    @DisplayName("should invite a corrected email anew instead of moving a person with another membership")
    void shouldNotMoveAPersonWithAnotherMembership() {
        Member invited = invitedOnlyHere(2L, Role.TREASURER, true);
        Organization other = new Organization();
        other.setId(9L);
        invited.addOrganization(other, Role.ADMIN);
        when(memberRepository.findById(2L)).thenReturn(invited);
        stubSuccessfulInvite(true);

        Member result = organizationMemberService.updateMember(testOrganization, 2L,
                new MemberUpdateInput(null, null, "right@example.com"), owner);

        assertNewInvitationInsteadOf(invited, result, Role.TREASURER);
    }

    @Test
    @DisplayName("should invite a corrected email anew instead of moving a person whose account was not made for it")
    void shouldNotMoveAPersonWhoseAccountExistedBefore() {
        Member invited = invitedOnlyHere(2L, Role.TREASURER, false);
        when(memberRepository.findById(2L)).thenReturn(invited);
        stubSuccessfulInvite(true);

        Member result = organizationMemberService.updateMember(testOrganization, 2L,
                new MemberUpdateInput(null, null, "right@example.com"), owner);

        assertNewInvitationInsteadOf(invited, result, Role.TREASURER);
    }

    @Test
    @DisplayName("should invite a corrected email anew instead of moving a person who has logged in")
    void shouldNotMoveAPersonWhoHasLoggedIn() {
        Member invited = invitedOnlyHere(2L, Role.TREASURER, true);
        invited.setStatus(MemberStatus.ACTIVE);
        when(memberRepository.findById(2L)).thenReturn(invited);
        stubSuccessfulInvite(true);

        Member result = organizationMemberService.updateMember(testOrganization, 2L,
                new MemberUpdateInput(null, null, "right@example.com"), owner);

        assertNewInvitationInsteadOf(invited, result, Role.TREASURER);
    }

    @Test
    @DisplayName("should keep the old invitation when inviting the corrected email fails")
    void shouldKeepTheOldInvitationWhenTheNewOneFails() {
        Member invited = invitedOnlyHere(2L, Role.TREASURER, false);
        when(memberRepository.findById(2L)).thenReturn(invited);
        doThrow(new jakarta.ws.rs.WebApplicationException(503)).when(identityProvisioningService)
                .inviteMember(any(), anyString());

        assertThrows(jakarta.ws.rs.WebApplicationException.class,
                () -> organizationMemberService.updateMember(testOrganization, 2L,
                        new MemberUpdateInput(null, null, "right@example.com"), owner));

        verify(persistenceDelegate, never()).withdrawInvitation(any(), any());
    }

    @Test
    @DisplayName("should drop the account made for a corrected address again, if unused, and keep the old invitation")
    void shouldDropTheNewAccountWhenPersistingTheCorrectionFails() {
        Member invited = invitedOnlyHere(2L, Role.ADMIN, true);
        invited.setKeycloakId("old-account");
        when(memberRepository.findById(2L)).thenReturn(invited);
        doThrow(new IllegalStateException("database is down")).when(persistenceDelegate)
                .persistMember(any(), any(), any(), anyBoolean());
        stubSuccessfulInvite(true);

        assertThrows(IllegalStateException.class,
                () -> organizationMemberService.updateMember(testOrganization, 2L,
                        new MemberUpdateInput(null, null, "right@example.com"), owner));

        verify(identityProvisioningService).deleteUnusedUser(KEYCLOAK_ID);
        verify(identityProvisioningService, never()).deleteUnusedUser("old-account");
        verify(identityProvisioningService, never()).deleteUser(anyString());
        verify(persistenceDelegate, never()).withdrawInvitation(any(), any());
    }

    @Test
    @DisplayName("should keep the email of a member who works in the organization")
    void shouldKeepEmailOfActiveMember() {
        Member active = memberWithId(2L, Role.ADMIN);
        // Not logged in as a person, yet working in this organization: the membership decides.
        active.setStatus(MemberStatus.INVITED);
        when(memberRepository.findById(2L)).thenReturn(active);

        ClientErrorException conflict = assertThrows(ClientErrorException.class,
                () -> organizationMemberService.updateMember(testOrganization, 2L,
                        new MemberUpdateInput(null, null, "other@example.com"), owner));

        assertEquals(409, conflict.getResponse().getStatus());
        verify(identityProvisioningService, never()).inviteMember(any(), anyString());
    }

    @Test
    @DisplayName("should correct only the invitation's name while the membership is pending")
    void shouldCorrectOnlyTheInvitationNameWhilePending() {
        Member invited = invitedOnlyHere(2L, Role.ADMIN, true);
        when(memberRepository.findById(2L)).thenReturn(invited);
        when(persistenceDelegate.correctName(any(), any(), any(), any(), anyBoolean())).thenReturn(invited);

        organizationMemberService.updateMember(testOrganization, 2L, new MemberUpdateInput("Kim", null, null), owner);

        verify(persistenceDelegate).correctName(2L, testOrganization, "Kim", null, false);
        verify(identityProvisioningService, never()).inviteMember(any(), anyString());
    }

    @Test
    @DisplayName("should not let the board redirect an owner's pending invitation")
    void shouldRejectTheBoardRedirectingAnOwnersInvitation() {
        Member board = memberWithId(3L, Role.ADMIN);
        Member invited = invitedOnlyHere(2L, Role.OWNER, true);
        when(memberRepository.findById(2L)).thenReturn(invited);

        assertThrows(ForbiddenException.class,
                () -> organizationMemberService.updateMember(testOrganization, 2L,
                        new MemberUpdateInput(null, null, "board@example.com"), board));

        verify(identityProvisioningService, never()).inviteMember(any(), anyString());
        verify(persistenceDelegate, never()).withdrawInvitation(any(), any());
    }

    @Test
    @DisplayName("should invite the address of a person with an account like any other")
    void shouldInviteTheAddressOfAnotherPersonLikeANewOne() {
        Member invited = invitedOnlyHere(2L, Role.ADMIN, true);
        invited.setKeycloakId("old-account");
        when(memberRepository.findById(2L)).thenReturn(invited);
        Member taken = existingAccount();
        when(memberRepository.findByEmailIgnoreCase(eq("taken@example.com"))).thenReturn(taken);
        when(persistenceDelegate.addMembership(any(), any(), any(), any(), any(), any(), any(), any(), anyBoolean()))
                .thenReturn(taken);
        when(membershipNotifier.notifyAddedToOrganization(any(), any(), any(), any())).thenReturn(true);

        Member result = organizationMemberService.updateMember(testOrganization, 2L,
                new MemberUpdateInput(null, null, "TAKEN@example.com"), owner);

        assertEquals(taken, result);
        verify(persistenceDelegate).addMembership(taken.id, taken.getEmail(), testOrganization, Role.ADMIN,
                "Invited-First", "Invited-Last", MemberStatus.INVITED, null, false);
        verify(persistenceDelegate).withdrawInvitation(2L, testOrganization);
    }

    /**
     * A person whose only membership is a pending invitation into the test organization, under the name "Invited-First
     * Invited-Last", who has never logged in.
     */
    private Member invitedOnlyHere(long id, Role role, boolean accountCreatedByInvitation) {
        Member invited = memberWithId(id, role);
        invited.setStatus(MemberStatus.INVITATION_FAILED);
        MemberOrganization membership = invited.membershipIn(testOrganization).orElseThrow();
        membership.setStatus(MemberStatus.INVITATION_FAILED);
        membership.setInvitedFirstName("Invited-First");
        membership.setInvitedLastName("Invited-Last");
        membership.setCreatedByInvitation(accountCreatedByInvitation);
        return invited;
    }

    /**
     * The person keeps everything, leaves the organization after the new address was invited with the same role and the
     * invitation's name, and nothing is written onto them.
     */
    private void assertNewInvitationInsteadOf(Member invited, Member result, Role role) {
        assertEquals("right@example.com", result.getEmail());
        assertEquals("Invited-First", result.getFirstName());
        assertEquals("Invited-Last", result.getLastName());
        assertEquals("member2@example.com", invited.getEmail());
        verify(persistenceDelegate).persistMember(result, testOrganization, role, true);
        var order = inOrder(persistenceDelegate);
        order.verify(persistenceDelegate).persistMember(any(), any(), any(), anyBoolean());
        order.verify(persistenceDelegate).withdrawInvitation(2L, testOrganization);
        verify(persistenceDelegate, never()).correctName(any(), any(), any(), any(), anyBoolean());
        verify(identityProvisioningService, never()).deleteUnusedUser(anyString());
        verify(identityProvisioningService, never()).deleteUser(anyString());
    }

    private Member memberWithId(long id, Role role) {
        Member member = new Member();
        member.id = id;
        member.setEmail("member" + id + "@example.com");
        member.setFirstName("Member");
        member.setLastName(String.valueOf(id));
        member.addOrganization(testOrganization, role);
        return member;
    }
}
