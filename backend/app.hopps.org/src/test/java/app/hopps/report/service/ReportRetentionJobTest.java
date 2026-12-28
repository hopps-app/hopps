package app.hopps.report.service;

import app.hopps.report.domain.ReportSource;
import app.hopps.report.domain.ReportStatus;
import app.hopps.report.domain.ReportType;
import app.hopps.report.domain.Topic;
import app.hopps.report.model.ReportContact;
import app.hopps.report.model.ReportInput;
import app.hopps.report.repository.ReportRepository;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@QuarkusTest
class ReportRetentionJobTest {

    @Inject
    ReportRetentionJob job;

    @Inject
    ReportService reports;

    @Inject
    AdminReportService admin;

    @Inject
    ReportRepository repository;

    private UUID report(String title) {
        return QuarkusTransaction.requiringNew()
                .call(() -> reports.store(
                        new ReportInput(ReportType.BUG, Topic.OTHER, title, "Text", null, null, null),
                        new ReportContact(ReportSource.WEBSITE, null, null, null, null, null)));
    }

    private boolean exists(UUID id) {
        return QuarkusTransaction.requiringNew().call(() -> repository.findById(id) != null);
    }

    @Test
    void aDoneReportGoesAYearAfterItWasDoneAndOpenOnesStay() {
        UUID done = report("Erledigt");
        UUID open = report("Offen");
        QuarkusTransaction.requiringNew().run(() -> admin.changeStatus(done, ReportStatus.DONE, "team"));

        assertTrue(job.deleteExpired(Instant.now()) >= 0);
        assertTrue(exists(done));

        int deleted = job.deleteExpired(Instant.now().plus(Duration.ofDays(366)));

        assertTrue(deleted >= 1);
        assertFalse(exists(done));
        assertTrue(exists(open));
    }
}
