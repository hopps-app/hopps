package app.hopps.chatbot.hoppler.conversation.service;

import app.hopps.chatbot.hoppler.shared.domain.ConversationChannel;
import app.hopps.chatbot.hoppler.conversation.repository.ConversationRepository;
import app.hopps.chatbot.hoppler.shared.org.UserOrganization;
import app.hopps.chatbot.hoppler.shared.security.CallerIdentity;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

@QuarkusTest
class ConversationServiceTest {

    @Inject
    ConversationService service;

    @Inject
    ConversationRepository conversations;

    @Test
    @Transactional
    void loggedInConversationIsBoundToUserAndOrganization() {
        var caller = new CallerIdentity("user-1", "anna@example.org", "Anna", Set.of());

        var conversation = service.start(ConversationChannel.APP, "de", caller,
                Optional.of(new UserOrganization(7L, "Testverein")));

        var stored = conversations.findById(conversation.getId());
        assertEquals("user-1", stored.getUserSub());
        assertEquals(7L, stored.getOrgId());
        assertEquals("Testverein", stored.getOrgName());
    }

    @Test
    @Transactional
    void loggedInWithoutOrganizationHasNoOrganization() {
        var caller = new CallerIdentity("user-2", null, null, Set.of());

        var conversation = service.start(ConversationChannel.APP, "en", caller, Optional.empty());

        var stored = conversations.findById(conversation.getId());
        assertEquals("user-2", stored.getUserSub());
        assertNull(stored.getOrgId());
    }

    @Test
    @Transactional
    void anonymousConversationHasNoUser() {
        var conversation = service.start(ConversationChannel.WEBSITE, "de", CallerIdentity.anonymous(),
                Optional.empty());

        assertNull(conversations.findById(conversation.getId()).getUserSub());
    }
}
