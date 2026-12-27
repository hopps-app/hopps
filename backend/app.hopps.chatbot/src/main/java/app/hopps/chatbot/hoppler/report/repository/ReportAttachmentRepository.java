package app.hopps.chatbot.hoppler.report.repository;

import app.hopps.chatbot.hoppler.report.domain.ReportAttachment;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class ReportAttachmentRepository implements PanacheRepositoryBase<ReportAttachment, UUID> {

    /** Screenshots of the conversation that no report has taken yet. */
    public long countUnbound(UUID conversationId) {
        return count("conversationId = ?1 and reportId is null", conversationId);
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
}
