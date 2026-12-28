package app.hopps.report.repository;

import app.hopps.report.domain.ReportAttachment;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@ApplicationScoped
public class ReportAttachmentRepository implements PanacheRepositoryBase<ReportAttachment, UUID> {

    /** Screenshots of the conversation that no report has taken yet. */
    public long countUnbound(UUID conversationId) {
        return count("conversationId = ?1 and reportId is null", conversationId);
    }

    /** Screenshots a logged-in person uploaded without a conversation (the plain form) that no report has taken yet. */
    public long countUnboundByUser(String userSub) {
        return count("conversationId is null and reportId is null and uploadedBy = ?1", userSub);
    }

    /** Screenshots of the conversation that no report has taken yet, oldest first. */
    public List<ReportAttachment> listUnbound(UUID conversationId) {
        return list("conversationId = ?1 and reportId is null order by createdAt", conversationId);
    }

    /** Screenshots no report took, uploaded before {@code cutoff}. */
    public List<ReportAttachment> findUnboundBefore(Instant cutoff) {
        return list("reportId is null and createdAt < ?1", cutoff);
    }

    public List<ReportAttachment> listByIds(List<UUID> ids) {
        return list("id in ?1", ids);
    }

    /** The screenshots of a report, oldest first. */
    public List<ReportAttachment> listByReport(UUID reportId) {
        return list("reportId = ?1 order by createdAt, id", reportId);
    }

    /** How many screenshots each of the reports has; reports without one are left out. */
    public Map<UUID, Long> countByReports(List<UUID> reportIds) {
        Map<UUID, Long> counts = new HashMap<>();
        if (reportIds.isEmpty()) {
            return counts;
        }
        getEntityManager()
                .createQuery("select reportId, count(*) from ReportAttachment where reportId in :ids group by reportId",
                        Object[].class)
                .setParameter("ids", reportIds)
                .getResultList()
                .forEach(row -> counts.put((UUID) row[0], (Long) row[1]));
        return counts;
    }
}
