package app.hopps.chatbot.hoppler.report.repository;

import app.hopps.chatbot.hoppler.report.domain.ReportAttachment;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class ReportAttachmentRepository implements PanacheRepositoryBase<ReportAttachment, UUID> {

    /** Screenshots of the conversation that no report has taken yet. */
    public long countUnbound(UUID conversationId) {
        return count("conversationId = ?1 and reportId is null", conversationId);
    }

    public List<ReportAttachment> listByIds(List<UUID> ids) {
        return list("id in ?1", ids);
    }
}
