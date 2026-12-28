package app.hopps.chatbot.hoppler.conversation.repository;

import app.hopps.chatbot.hoppler.conversation.domain.Conversation;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.UUID;

@ApplicationScoped
public class ConversationRepository implements PanacheRepositoryBase<Conversation, UUID> {

    /**
     * Deletes the conversations without activity since {@code cutoff}. The database deletes their messages and clears
     * the link of reports and screenshots.
     *
     * @return how many conversations were deleted
     */
    @Transactional
    public int deleteInactiveBefore(Instant cutoff) {
        return getEntityManager().createQuery("delete from Conversation c where c.lastActivityAt < :cutoff")
                .setParameter("cutoff", cutoff)
                .executeUpdate();
    }
}
