package app.hopps.chatbot.hoppler.chat.repository;

import app.hopps.chatbot.hoppler.chat.domain.Conversation;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.UUID;

@ApplicationScoped
public class ConversationRepository implements PanacheRepositoryBase<Conversation, UUID> {
}
