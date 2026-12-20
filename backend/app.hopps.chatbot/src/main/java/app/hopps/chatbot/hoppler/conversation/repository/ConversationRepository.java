package app.hopps.chatbot.hoppler.conversation.repository;

import app.hopps.chatbot.hoppler.conversation.domain.Conversation;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.UUID;

@ApplicationScoped
public class ConversationRepository implements PanacheRepositoryBase<Conversation, UUID> {
}
