package app.hopps.chatbot.hoppler.report.repository;

import app.hopps.chatbot.hoppler.report.domain.Report;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.UUID;

@ApplicationScoped
public class ReportRepository implements PanacheRepositoryBase<Report, UUID> {
}
