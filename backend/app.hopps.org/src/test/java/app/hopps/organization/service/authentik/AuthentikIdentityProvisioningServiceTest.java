package app.hopps.organization.service.authentik;

import app.hopps.member.domain.Member;
import app.hopps.member.domain.MemberStatus;
import app.hopps.organization.service.IdentityProvisioningService;
import app.hopps.organization.service.InvitationResult;
import app.hopps.shared.tenancy.TenancyService;
import jakarta.ws.rs.ClientErrorException;
import jakarta.ws.rs.ForbiddenException;
import jakarta.ws.rs.WebApplicationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AuthentikIdentityProvisioningServiceTest {

    private static final String EMAIL = "founder@example.org";
    private static final String PASSWORD = "testPassword";
    private static final AuthentikUser ACCOUNT = new AuthentikUser(42L, "uuid-42", EMAIL, "Fiona Founder", EMAIL, true,
            null);
    private static final AuthentikUser USED_ACCOUNT = new AuthentikUser(42L, "uuid-42", EMAIL, "Fiona Founder", EMAIL,
            true, "2026-11-30T09:15:00Z");
    private static final String EMAIL_STAGE = "stage-1";

    AuthentikApi api;
    TenancyService tenancyService;
    AuthentikSettings settings;
    AuthentikIdentityProvisioningService service;
    Member founder;

    @BeforeEach
    void setUp() {
        api = mock(AuthentikApi.class);
        service = new AuthentikIdentityProvisioningService();
        service.api = api;
        service.recoveryEmailStageId = Optional.empty();
        service.invitationLifespanSeconds = 3600;
        tenancyService = mock(TenancyService.class);
        service.tenancyService = tenancyService;
        settings = mock(AuthentikSettings.class);
        service.settings = settings;

        founder = new Member();
        founder.setFirstName("Fiona");
        founder.setLastName("Founder");
        founder.setEmail(EMAIL);
    }

    @Test
    void createOwnerCreatesTheAccountWithTheChosenPassword() {
        when(api.findUsersByEmail(EMAIL)).thenReturn(new AuthentikList<>(List.of()));
        when(api.createUser(any())).thenReturn(ACCOUNT);

        service.createOwner(founder, PASSWORD);

        verify(api).setPassword(42L, new AuthentikPasswordRequest(PASSWORD));
        assertEquals("uuid-42", founder.getKeycloakId());
        // They picked a password during registration, so they can log in right away.
        assertEquals(MemberStatus.ACTIVE, founder.getStatus());
    }

    @Test
    void createOwnerLeavesAnExistingAccountAlone() {
        when(api.findUsersByEmail(EMAIL)).thenReturn(new AuthentikList<>(List.of(ACCOUNT)));

        ClientErrorException e = assertThrows(ClientErrorException.class, () -> service.createOwner(founder, PASSWORD));

        assertEquals(409, e.getResponse().getStatus());
        verify(api, never()).createUser(any());
        verify(api, never()).setPassword(anyLong(), any());
        assertNull(founder.getKeycloakId());
    }

    @Test
    void createOwnerRemovesTheAccountWhenThePasswordIsRejected() {
        when(api.findUsersByEmail(EMAIL)).thenReturn(new AuthentikList<>(List.of()));
        when(api.createUser(any())).thenReturn(ACCOUNT);
        when(api.findUsersByUuid("uuid-42")).thenReturn(new AuthentikList<>(List.of(ACCOUNT)));
        doThrow(new WebApplicationException(400)).when(api).setPassword(anyLong(), any());

        assertThrows(WebApplicationException.class, () -> service.createOwner(founder, PASSWORD));

        verify(api).deleteUser(42L);
        assertNull(founder.getKeycloakId());
    }

    @Test
    void createOwnerRefusesAnEmptyPassword() {
        assertThrows(IllegalArgumentException.class, () -> service.createOwner(founder, ""));

        verify(api, never()).createUser(any());
    }

    @Test
    void inviteMemberEmailsAnExistingAccountThatWasNeverUsed() {
        service.recoveryEmailStageId = Optional.of(EMAIL_STAGE);
        when(api.findUsersByEmail(EMAIL)).thenReturn(new AuthentikList<>(List.of(ACCOUNT)));

        InvitationResult result = service.inviteMember(founder, "member");

        verify(api).sendRecoveryEmail(eq(42L), eq(EMAIL_STAGE), any());
        verify(api, never()).createUser(any());
        verify(api, never()).createRecoveryLink(anyLong(), any());
        assertEquals(new InvitationResult(false, false), result);
        assertEquals("uuid-42", founder.getKeycloakId());
        assertEquals(MemberStatus.INVITED, founder.getStatus());
        assertNull(founder.getSetupLink());
    }

    @Test
    void inviteMemberNeverHandsOutALinkForAnExistingAccountItCannotEmail() {
        when(tenancyService.isSingle()).thenReturn(true);
        when(api.findUsersByEmail(EMAIL)).thenReturn(new AuthentikList<>(List.of(ACCOUNT)));

        InvitationResult result = service.inviteMember(founder, "member");

        verify(api, never()).createRecoveryLink(anyLong(), any());
        assertEquals(new InvitationResult(false, false), result);
        assertEquals(MemberStatus.INVITATION_FAILED, founder.getStatus());
        assertNull(founder.getSetupLink());
    }

    @Test
    void inviteMemberLeavesTellingAPersonWhoUsesTheirAccountToHopps() {
        service.recoveryEmailStageId = Optional.of(EMAIL_STAGE);
        when(api.findUsersByEmail(EMAIL)).thenReturn(new AuthentikList<>(List.of(USED_ACCOUNT)));

        InvitationResult result = service.inviteMember(founder, "member");

        verify(api, never()).sendRecoveryEmail(anyLong(), anyString(), any());
        assertEquals(InvitationResult.linkedWithoutEmail(), result);
        assertEquals("uuid-42", founder.getKeycloakId());
        assertEquals(MemberStatus.INVITED, founder.getStatus());
    }

    @Test
    void inviteMemberMakesNoSetupLinkWithSeveralOrganizations() {
        when(tenancyService.isSingle()).thenReturn(false);
        when(api.findUsersByEmail(EMAIL)).thenReturn(new AuthentikList<>(List.of()));
        when(api.createUser(any())).thenReturn(ACCOUNT);

        InvitationResult result = service.inviteMember(founder, "member");

        verify(api, never()).createRecoveryLink(anyLong(), any());
        assertEquals(new InvitationResult(true, false), result);
        assertEquals(MemberStatus.INVITATION_FAILED, founder.getStatus());
        assertNull(founder.getSetupLink());
    }

    @Test
    void inviteMemberMakesASetupLinkWithOneOrganization() {
        when(tenancyService.isSingle()).thenReturn(true);
        when(api.findUsersByEmail(EMAIL)).thenReturn(new AuthentikList<>(List.of()));
        when(api.createUser(any())).thenReturn(ACCOUNT);
        when(api.createRecoveryLink(eq(42L), any())).thenReturn(new AuthentikLink("https://idp.example/recover"));

        service.inviteMember(founder, "member");

        assertEquals(MemberStatus.INVITATION_FAILED, founder.getStatus());
        assertEquals("https://idp.example/recover", founder.getSetupLink());
    }

    @Test
    void externalAccountsCloseTheSignUpWithAPassword() {
        when(settings.isExternal()).thenReturn(true);

        ForbiddenException e = assertThrows(ForbiddenException.class, () -> service.createOwner(founder, PASSWORD));

        assertEquals(403, e.getResponse().getStatus());
        verifyNoInteractions(api);
        assertNull(founder.getKeycloakId());
    }

    @Test
    void externalAccountsLinkTheAccountTheTokenMayLookUp() {
        when(settings.isExternal()).thenReturn(true);
        when(settings.hasApiToken()).thenReturn(true);
        when(api.findUsersByEmail(EMAIL)).thenReturn(new AuthentikList<>(List.of(USED_ACCOUNT)));

        InvitationResult result = service.inviteMember(founder, "member");

        // hopps tells the person itself, Authentik sends nothing, and nothing is created there
        assertEquals(InvitationResult.linkedWithoutEmail(), result);
        assertEquals("uuid-42", founder.getKeycloakId());
        assertEquals(MemberStatus.INVITED, founder.getStatus());
        verify(api, never()).createUser(any());
        verify(api, never()).sendRecoveryEmail(anyLong(), anyString(), any());
    }

    @Test
    void externalAccountsWaitForTheFirstLoginWithoutAnAccount() {
        when(settings.isExternal()).thenReturn(true);
        when(settings.hasApiToken()).thenReturn(true);
        when(api.findUsersByEmail(EMAIL)).thenReturn(new AuthentikList<>(List.of()));

        InvitationResult result = service.inviteMember(founder, "member");

        assertEquals(InvitationResult.linkedWithoutEmail(), result);
        assertNull(founder.getKeycloakId());
        assertEquals(MemberStatus.INVITED, founder.getStatus());
        verify(api, never()).createUser(any());
    }

    @Test
    void externalAccountsInviteWithoutAnyToken() {
        when(settings.isExternal()).thenReturn(true);

        InvitationResult result = service.inviteMember(founder, "member");

        assertEquals(InvitationResult.linkedWithoutEmail(), result);
        assertNull(founder.getKeycloakId());
        verifyNoInteractions(api);
    }

    @Test
    void externalAccountsInviteEvenIfTheLookUpFails() {
        when(settings.isExternal()).thenReturn(true);
        when(settings.hasApiToken()).thenReturn(true);
        when(api.findUsersByEmail(EMAIL)).thenThrow(new WebApplicationException(403));

        InvitationResult result = service.inviteMember(founder, "member");

        assertEquals(InvitationResult.linkedWithoutEmail(), result);
        assertNull(founder.getKeycloakId());
        assertEquals(MemberStatus.INVITED, founder.getStatus());
    }

    @Test
    void externalAccountsAreNeverDeleted() {
        when(settings.isExternal()).thenReturn(true);

        service.deleteUser("uuid-42");
        assertFalse(service.deleteUnusedUser("uuid-42"));
        assertEquals(IdentityProvisioningService.AccountDeletion.IN_USE, service.deleteIfUnused("uuid-42"));

        verifyNoInteractions(api);
    }
}
