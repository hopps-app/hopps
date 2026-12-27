package app.hopps.chatbot.hoppler.conversation.repository;

import app.hopps.chatbot.hoppler.conversation.domain.AnswerKind;
import app.hopps.chatbot.hoppler.conversation.domain.Message;
import app.hopps.chatbot.hoppler.conversation.domain.MessageRole;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class MessageRepository implements PanacheRepository<Message> {

    /** The latest messages of one conversation, oldest first. */
    public List<Message> recent(UUID conversationId, int limit) {
        List<Message> latest = new ArrayList<>(
                find("conversationId = ?1 order by id desc", conversationId).page(0, limit).list());
        Collections.reverse(latest);
        return latest;
    }

    /** Whether Hoppler gave an answer of this kind anywhere in the conversation, not only in the recent messages. */
    public boolean hasAnswerOfKind(UUID conversationId, AnswerKind kind) {
        return count("conversationId = ?1 and kind = ?2", conversationId, kind) > 0;
    }

    public long countOf(UUID conversationId) {
        return count("conversationId", conversationId);
    }

    /** The articles of the latest answer that used any, empty when there is none. */
    public List<String> latestArticleIds(UUID conversationId) {
        return find("conversationId = ?1 and role = ?2 and articleIds is not null order by id desc", conversationId,
                MessageRole.ASSISTANT).firstResultOptional().map(Message::getArticleIds).orElse(List.of());
    }

    /** Stores a question with its answer together and marks the conversation as active. */
    @Transactional
    public void saveExchange(Message question, Message answer, Instant now) {
        persist(question);
        persist(answer);
        getEntityManager()
                .createQuery("update Conversation c set c.lastActivityAt = :now where c.id = :id")
                .setParameter("now", now)
                .setParameter("id", question.getConversationId())
                .executeUpdate();
    }
}
