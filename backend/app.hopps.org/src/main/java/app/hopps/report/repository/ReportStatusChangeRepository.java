package app.hopps.report.repository;

import app.hopps.report.domain.ReportStatusChange;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class ReportStatusChangeRepository implements PanacheRepository<ReportStatusChange> {

    /** The history of a report, oldest first. */
    public List<ReportStatusChange> listByReport(UUID reportId) {
        return list("reportId = ?1 order by changedAt, id", reportId);
    }

    public void deleteByReport(UUID reportId) {
        delete("reportId", reportId);
    }
}
