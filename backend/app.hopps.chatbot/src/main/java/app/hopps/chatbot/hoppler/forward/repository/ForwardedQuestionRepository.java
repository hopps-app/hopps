package app.hopps.chatbot.hoppler.forward.repository;

import app.hopps.chatbot.hoppler.forward.domain.ForwardedQuestion;
import app.hopps.chatbot.hoppler.forward.domain.QuestionStatus;
import app.hopps.chatbot.hoppler.shared.domain.Topic;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.Query;
import jakarta.persistence.TypedQuery;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@ApplicationScoped
public class ForwardedQuestionRepository implements PanacheRepositoryBase<ForwardedQuestion, UUID> {

    /** The fields the list can be sorted by. */
    public static final Set<String> SORTABLE = Set.of("createdAt", "topic", "status", "title",
            "reporterOrgName");

    /**
     * The reports whose retention period is over: done ones from before {@code doneBefore}, and questions the team
     * answered before {@code answeredBefore}. Open questions are never listed.
     */
    public List<UUID> findExpiredIds(Instant doneBefore, Instant answeredBefore, int limit) {
        return getEntityManager().createQuery(
                "select r.id from ForwardedQuestion r where (r.status = :done and r.doneAt < :doneBefore) or r.answeredAt < :answeredBefore order by r.createdAt",
                UUID.class)
                .setParameter("done", QuestionStatus.DONE)
                .setParameter("doneBefore", doneBefore)
                .setParameter("answeredBefore", answeredBefore)
                .setMaxResults(limit)
                .getResultList();
    }

    /**
     * @param sortField
     *            one of {@link #SORTABLE}
     * @param offset
     *            index of the first question
     */
    public List<ForwardedQuestion> find(QuestionFilter filter, String sortField, boolean ascending, int offset,
            int size) {
        if (!SORTABLE.contains(sortField)) {
            throw new IllegalArgumentException("Cannot sort by " + sortField);
        }
        String hql = "from ForwardedQuestion r" + filter.where() + " order by r." + sortField
                + (ascending ? " asc" : " desc")
                + ", r.createdAt desc, r.id";
        TypedQuery<ForwardedQuestion> query = getEntityManager().createQuery(hql, ForwardedQuestion.class);
        bind(query, filter.parameters());
        return query.setFirstResult(offset).setMaxResults(size).getResultList();
    }

    /** The reports an account sent, newest first. */
    public List<ForwardedQuestion> findByUser(String userSub, int limit) {
        return getEntityManager()
                .createQuery("from ForwardedQuestion r where r.userSub = :sub order by r.createdAt desc, r.id",
                        ForwardedQuestion.class)
                .setParameter("sub", userSub)
                .setMaxResults(limit)
                .getResultList();
    }

    /** All reports matching the filter, newest first. */
    public List<ForwardedQuestion> findAll(QuestionFilter filter) {
        TypedQuery<ForwardedQuestion> query = getEntityManager()
                .createQuery("from ForwardedQuestion r" + filter.where() + " order by r.createdAt desc, r.id",
                        ForwardedQuestion.class);
        bind(query, filter.parameters());
        return query.getResultList();
    }

    public long countMatching(QuestionFilter filter) {
        TypedQuery<Long> query = getEntityManager()
                .createQuery("select count(*) from ForwardedQuestion r" + filter.where(), Long.class);
        bind(query, filter.parameters());
        return query.getSingleResult();
    }

    /** How many questions there are for each topic. */
    public Map<Topic, Long> countByTopic(QuestionFilter filter) {
        TypedQuery<Object[]> query = getEntityManager().createQuery(
                "select r.topic, count(*) from ForwardedQuestion r" + filter.where() + " group by r.topic",
                Object[].class);
        bind(query, filter.parameters());
        Map<Topic, Long> counts = new java.util.EnumMap<>(Topic.class);
        query.getResultList().forEach(row -> counts.put((Topic) row[0], (Long) row[1]));
        return counts;
    }

    /** Questions nobody has opened yet. */
    public long countNew() {
        return count("status", QuestionStatus.NEW);
    }

    /** Forwarded questions that are not done. */
    public long countOpenQuestions() {
        return count("status <> ?1", QuestionStatus.DONE);
    }

    /** How many reports there are in each status. */
    public Map<QuestionStatus, Long> countByStatus(QuestionFilter filter) {
        TypedQuery<Object[]> query = getEntityManager().createQuery(
                "select r.status, count(*) from ForwardedQuestion r" + filter.where() + " group by r.status",
                Object[].class);
        bind(query, filter.parameters());
        Map<QuestionStatus, Long> counts = new java.util.EnumMap<>(QuestionStatus.class);
        for (QuestionStatus status : QuestionStatus.values()) {
            counts.put(status, 0L);
        }
        query.getResultList().forEach(row -> counts.put((QuestionStatus) row[0], (Long) row[1]));
        return counts;
    }

    private static void bind(Query query, Map<String, Object> parameters) {
        parameters.forEach(query::setParameter);
    }
}
