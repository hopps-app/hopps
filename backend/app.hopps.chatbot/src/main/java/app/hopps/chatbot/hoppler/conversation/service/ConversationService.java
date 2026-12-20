package app.hopps.chatbot.hoppler.conversation.service;

import app.hopps.chatbot.hoppler.conversation.domain.Conversation;
import app.hopps.chatbot.hoppler.shared.domain.ConversationChannel;
import app.hopps.chatbot.hoppler.conversation.repository.ConversationRepository;
import app.hopps.chatbot.hoppler.shared.org.UserOrganization;
import app.hopps.chatbot.hoppler.shared.security.CallerIdentity;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.Optional;

@ApplicationScoped
public class ConversationService {

    private final ConversationRepository conversations;

    public ConversationService(ConversationRepository conversations) {
        this.conversations = conversations;
    }

    /**
     * Starts a conversation. A logged-in caller is bound to it by its token subject and organization; an anonymous
     * caller is only bound by the conversation token the API returns.
     */
    @Transactional
    public Conversation start(ConversationChannel channel, String lang, CallerIdentity caller,
            Optional<UserOrganization> organization) {
        Conversation conversation = new Conversation(channel, lang, Instant.now());
        if (caller.isAuthenticated()) {
            conversation.setUser(caller.sub(), organization.map(UserOrganization::id).orElse(null),
                    organization.map(UserOrganization::name).orElse(null));
        }
        conversations.persist(conversation);
        return conversation;
    }
}
