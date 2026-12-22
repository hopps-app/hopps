package app.hopps.chatbot.hoppler.conversation.service;

import app.hopps.chatbot.hoppler.conversation.domain.Conversation;
import app.hopps.chatbot.hoppler.shared.domain.ConversationChannel;
import app.hopps.chatbot.hoppler.conversation.repository.ConversationRepository;
import app.hopps.chatbot.hoppler.shared.org.UserOrganization;
import app.hopps.chatbot.hoppler.shared.security.CallerIdentity;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.NotFoundException;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class ConversationService {

    private final ConversationRepository conversations;
    private final ConversationTokens tokens;

    public ConversationService(ConversationRepository conversations, ConversationTokens tokens) {
        this.conversations = conversations;
        this.tokens = tokens;
    }

    /**
     * The conversation the caller may write to: a logged-in caller owns the conversations started with its token, an
     * anonymous visitor the one its conversation token was issued for. Anything else is reported as not found, so the
     * existence of a conversation is not revealed.
     *
     * @throws NotFoundException
     *             when the conversation does not exist or does not belong to the caller
     */
    public Conversation requireOwned(UUID id, CallerIdentity caller, String conversationToken) {
        Conversation conversation = conversations.findById(id);
        if (conversation == null) {
            throw new NotFoundException();
        }
        boolean owned = conversation.getUserSub() != null
                ? caller.isAuthenticated() && conversation.getUserSub().equals(caller.sub())
                : tokens.verify(conversationToken).filter(id::equals).isPresent();
        if (!owned) {
            throw new NotFoundException();
        }
        return conversation;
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
