package app.hopps.chatbot.hoppler.report.repository;

import app.hopps.chatbot.hoppler.report.domain.Report;
import app.hopps.chatbot.hoppler.report.domain.ReportStatus;
import app.hopps.chatbot.hoppler.shared.domain.ReportType;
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
public class ReportRepository implements PanacheRepositoryBase<Report, UUID> {

    /** The fields the list can be sorted by. */
    public static final Set<String> SORTABLE = Set.of("createdAt", "type", "topic", "status", "title",
            "reporterOrgName");

    /** One cell of the matrix type by topic. */
    public record Cell(ReportType type, Topic topic, long count) {
    }

    /**
     * @param sortField
     *            one of {@link #SORTABLE}
     * @param offset
     *            index of the first report
     */
    /**
     * The reports whose retention period is over: done ones from before {@code doneBefore}, and questions the team
     * answered before {@code answeredBefore}. Open reports are never listed.
     */
    public List<UUID> findExpiredIds(Instant doneBefore, Instant answeredBefore, int limit) {
        return getEntityManager().createQuery(
                "select r.id from Report r where (r.status = :done and r.doneAt < :doneBefore) or (r.type = :question and r.answeredAt < :answeredBefore) order by r.createdAt",
                UUID.class)
                .setParameter("done", ReportStatus.DONE)
                .setParameter("doneBefore", doneBefore)
                .setParameter("question", ReportType.QUESTION)
                .setParameter("answeredBefore", answeredBefore)
                .setMaxResults(limit)
                .getResultList();
    }

    public List<Report> find(ReportFilter filter, String sortField, boolean ascending, int offset, int size) {
        if (!SORTABLE.contains(sortField)) {
            throw new IllegalArgumentException("Cannot sort by " + sortField);
        }
        String hql = "from Report r" + filter.where() + " order by r." + sortField + (ascending ? " asc" : " desc")
                + ", r.createdAt desc, r.id";
        TypedQuery<Report> query = getEntityManager().createQuery(hql, Report.class);
        bind(query, filter.parameters());
        return query.setFirstResult(offset).setMaxResults(size).getResultList();
    }

    /** The reports an account sent, newest first. */
    public List<Report> findByUser(String userSub, int limit) {
        return getEntityManager()
                .createQuery("from Report r where r.userSub = :sub order by r.createdAt desc, r.id", Report.class)
                .setParameter("sub", userSub)
                .setMaxResults(limit)
                .getResultList();
    }

    /** All reports matching the filter, newest first. */
    public List<Report> findAll(ReportFilter filter) {
        TypedQuery<Report> query = getEntityManager()
                .createQuery("from Report r" + filter.where() + " order by r.createdAt desc, r.id", Report.class);
        bind(query, filter.parameters());
        return query.getResultList();
    }

    public long countMatching(ReportFilter filter) {
        TypedQuery<Long> query = getEntityManager()
                .createQuery("select count(*) from Report r" + filter.where(), Long.class);
        bind(query, filter.parameters());
        return query.getSingleResult();
    }

    /** How many reports there are for each type and topic. */
    public List<Cell> countByTypeAndTopic(ReportFilter filter) {
        TypedQuery<Object[]> query = getEntityManager().createQuery(
                "select r.type, r.topic, count(*) from Report r" + filter.where() + " group by r.type, r.topic",
                Object[].class);
        bind(query, filter.parameters());
        return query.getResultList()
                .stream()
                .map(row -> new Cell((ReportType) row[0], (Topic) row[1], (Long) row[2]))
                .toList();
    }

    /** Reports of any type nobody has opened yet. */
    public long countNew() {
        return count("status", ReportStatus.NEW);
    }

    /** Forwarded questions that are not done. */
    public long countOpenQuestions() {
        return count("type = ?1 and status <> ?2", ReportType.QUESTION, ReportStatus.DONE);
    }

    /** How many reports there are in each status. */
    public Map<ReportStatus, Long> countByStatus(ReportFilter filter) {
        TypedQuery<Object[]> query = getEntityManager().createQuery(
                "select r.status, count(*) from Report r" + filter.where() + " group by r.status", Object[].class);
        bind(query, filter.parameters());
        Map<ReportStatus, Long> counts = new java.util.EnumMap<>(ReportStatus.class);
        for (ReportStatus status : ReportStatus.values()) {
            counts.put(status, 0L);
        }
        query.getResultList().forEach(row -> counts.put((ReportStatus) row[0], (Long) row[1]));
        return counts;
    }

    private static void bind(Query query, Map<String, Object> parameters) {
        parameters.forEach(query::setParameter);
    }
}
