package app.hopps.chatbot.hoppler.question.repository;

import app.hopps.chatbot.hoppler.conversation.domain.AnswerKind;
import app.hopps.chatbot.hoppler.question.domain.QuestionLogEntry;
import app.hopps.chatbot.hoppler.shared.domain.Topic;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@ApplicationScoped
public class QuestionLogRepository implements PanacheRepository<QuestionLogEntry> {

    /**
     * Deletes the entries from before {@code cutoff}. Messages that point at one lose the link.
     *
     * @return how many entries were deleted
     */
    @Transactional
    public int deleteBefore(Instant cutoff) {
        return getEntityManager().createQuery("delete from QuestionLogEntry e where e.createdAt < :cutoff")
                .setParameter("cutoff", cutoff)
                .executeUpdate();
    }

    /** The questions about one topic: all, those left unanswered and those forwarded to the team. */
    public record TopicCount(Topic topic, long questions, long unanswered, long forwarded) {
    }

    /**
     * @param from
     *            questions at or after this instant, may be {@code null}
     * @param to
     *            questions before this instant, may be {@code null}
     */
    public List<TopicCount> countByTopic(Instant from, Instant to) {
        Map<String, Object> params = new HashMap<>();
        String where = where(null, null, from, to, params);
        var query = getEntityManager().createQuery(
                "select e.topic, count(*), sum(case when e.kind = :unknown then 1 else 0 end), sum(case when e.forwarded then 1 else 0 end) from QuestionLogEntry e"
                        + where + " group by e.topic order by count(*) desc",
                Object[].class).setParameter("unknown", AnswerKind.UNKNOWN);
        params.forEach(query::setParameter);
        return query.getResultList()
                .stream()
                .map(row -> new TopicCount((Topic) row[0], (Long) row[1], ((Number) row[2]).longValue(),
                        ((Number) row[3]).longValue()))
                .toList();
    }

    /** The entries matching the filters, newest first. All filters are optional. */
    public List<QuestionLogEntry> find(AnswerKind kind, Topic topic, Instant from, Instant to, int offset, int size) {
        Map<String, Object> params = new HashMap<>();
        String where = where(kind, topic, from, to, params);
        var query = getEntityManager()
                .createQuery("from QuestionLogEntry e" + where + " order by e.createdAt desc, e.id desc",
                        QuestionLogEntry.class);
        params.forEach(query::setParameter);
        return query.setFirstResult(offset).setMaxResults(size).getResultList();
    }

    public long countMatching(AnswerKind kind, Topic topic, Instant from, Instant to) {
        Map<String, Object> params = new HashMap<>();
        String where = where(kind, topic, from, to, params);
        var query = getEntityManager().createQuery("select count(*) from QuestionLogEntry e" + where, Long.class);
        params.forEach(query::setParameter);
        return query.getSingleResult();
    }

    private static String where(AnswerKind kind, Topic topic, Instant from, Instant to, Map<String, Object> params) {
        List<String> parts = new ArrayList<>();
        if (kind != null) {
            parts.add("e.kind = :kind");
            params.put("kind", kind);
        }
        if (topic != null) {
            parts.add("e.topic = :topic");
            params.put("topic", topic);
        }
        if (from != null) {
            parts.add("e.createdAt >= :from");
            params.put("from", from);
        }
        if (to != null) {
            parts.add("e.createdAt < :to");
            params.put("to", to);
        }
        return parts.isEmpty() ? "" : " where " + String.join(" and ", parts);
    }
}
