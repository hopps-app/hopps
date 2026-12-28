package app.hopps.chatbot.hoppler.conversation.api;

import app.hopps.chatbot.hoppler.conversation.api.dto.StartConversationRequest;
import app.hopps.chatbot.hoppler.conversation.domain.Conversation;
import app.hopps.chatbot.hoppler.shared.domain.ConversationChannel;
import app.hopps.chatbot.hoppler.conversation.service.ConversationService;
import app.hopps.chatbot.hoppler.conversation.service.ConversationTokens;
import app.hopps.chatbot.hoppler.shared.org.OrgUserGateway;
import app.hopps.chatbot.hoppler.shared.org.UserOrganization;
import app.hopps.chatbot.hoppler.shared.security.CallerIdentity;
import io.quarkus.security.identity.SecurityIdentity;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import java.time.Instant;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What {@link ChatResource} does for a logged-in caller, with the identity and org mocked.
 */
class ChatResourceIdentityTest {

    private final SecurityIdentity identity = Mockito.mock(SecurityIdentity.class);
    private final OrgUserGateway org = Mockito.mock(OrgUserGateway.class);
    private final ConversationService conversations = Mockito.mock(ConversationService.class);
    private final ConversationTokens tokens = Mockito.mock(ConversationTokens.class);
    private final ChatResource resource = new ChatResource(identity, org, conversations, tokens,
            new app.hopps.chatbot.hoppler.report.kind.ReportKinds(java.util.List.of()),
            Mockito.mock(app.hopps.chatbot.hoppler.shared.budget.LlmHealth.class));

    private void loginAs(String sub, String email, String name) {
        JsonWebToken token = Mockito.mock(JsonWebToken.class);
        Mockito.when(token.getSubject()).thenReturn(sub);
        Mockito.when(token.getClaim("email")).thenReturn(email);
        Mockito.when(token.getClaim("name")).thenReturn(name);
        Mockito.when(identity.isAnonymous()).thenReturn(false);
        Mockito.when(identity.getPrincipal()).thenReturn(token);
        Mockito.when(identity.getRoles()).thenReturn(Set.of());
    }

    @Test
    void contextHasNameAndOrganization() {
        loginAs("user-1", "anna@example.org", "Anna Beispiel");
        Mockito.when(org.findMyOrganization()).thenReturn(Optional.of(new UserOrganization(7L, "Testverein")));

        var context = resource.getContext();

        assertFalse(context.anonymous());
        assertEquals("Anna", context.displayName());
        assertEquals("Testverein", context.organizationName());
    }

    @Test
    void contextHasNoNameWithoutOneAndNeverShowsTheEmail() {
        loginAs("user-2", "bert@example.org", null);
        Mockito.when(org.findMyOrganization()).thenReturn(Optional.empty());

        var context = resource.getContext();

        assertNull(context.displayName());
        assertNull(context.organizationName());
    }

    @Test
    void anonymousContextDoesNotAskOrg() {
        Mockito.when(identity.isAnonymous()).thenReturn(true);

        assertTrue(resource.getContext().anonymous());
        Mockito.verifyNoInteractions(org);
    }

    @Test
    void organizationThatSwitchedHopplerOffGetsNoConversation() {
        loginAs("user-1", "anna@example.org", "Anna Beispiel");
        Mockito.when(org.findMyOrganization()).thenReturn(Optional.of(new UserOrganization(7L, "Testverein", false)));

        var refused = assertThrows(jakarta.ws.rs.ForbiddenException.class,
                () -> resource.startConversation(new StartConversationRequest(ConversationChannel.APP, null)));

        assertEquals(403, refused.getResponse().getStatus());
        Mockito.verifyNoInteractions(conversations);
    }

    @Test
    void organizationWithoutTheFlagStillGetsConversations() {
        loginAs("user-1", "anna@example.org", "Anna Beispiel");
        Mockito.when(org.findMyOrganization()).thenReturn(Optional.of(new UserOrganization(7L, "Testverein", null)));
        Mockito.when(conversations.start(Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any()))
                .thenReturn(new Conversation(ConversationChannel.APP, "de", Instant.now()));

        var created = resource.startConversation(new StartConversationRequest(ConversationChannel.APP, null));

        assertNotNull(created);
    }

    @Test
    void loggedInConversationGetsNoTokenAndPassesTheCaller() {
        loginAs("user-1", "anna@example.org", "Anna Beispiel");
        var organization = Optional.of(new UserOrganization(7L, "Testverein"));
        Mockito.when(org.findMyOrganization()).thenReturn(organization);
        Mockito.when(conversations.start(Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any()))
                .thenReturn(new Conversation(ConversationChannel.APP, "de", Instant.now()));

        var created = resource.startConversation(new StartConversationRequest(ConversationChannel.APP, null));

        assertNull(created.conversationToken());
        Mockito.verifyNoInteractions(tokens);
        ArgumentCaptor<CallerIdentity> caller = ArgumentCaptor.forClass(CallerIdentity.class);
        Mockito.verify(conversations)
                .start(Mockito.eq(ConversationChannel.APP), Mockito.eq("de"), caller.capture(),
                        Mockito.eq(organization));
        assertEquals("user-1", caller.getValue().sub());
    }
}
