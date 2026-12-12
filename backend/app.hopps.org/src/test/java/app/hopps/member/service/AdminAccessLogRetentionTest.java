package app.hopps.member.service;

import app.hopps.member.domain.ImpersonationAudit;
import app.hopps.member.domain.SupportAccessAudit;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Runs with the period of 365 days set for the test profile in {@code application.properties}.
 */
@QuarkusTest
class AdminAccessLogRetentionTest {

    private static final Instant NOW = Instant.parse("2026-12-12T03:15:00Z");
    private static final Instant CUTOFF = NOW.minus(Duration.ofDays(365));

    @Inject
    AdminAccessLogRetention task;

    @BeforeEach
    void clearLogs() {
        QuarkusTransaction.requiringNew().run(() -> {
            ImpersonationAudit.deleteAll();
            SupportAccessAudit.deleteAll();
        });
    }

    @Test
    @DisplayName("keeps rows at the cutoff and deletes older rows of both logs")
    void deletesOlderThanThePeriod() {
        for (Instant createdAt : new Instant[] { NOW, CUTOFF, CUTOFF.minus(Duration.ofDays(1)),
                CUTOFF.minus(Duration.ofDays(400)) }) {
            insertImpersonation(createdAt);
            insertSupportAccess(createdAt);
        }

        assertEquals(4, task.prune(NOW).orElseThrow().deleted());

        assertEquals(2, QuarkusTransaction.requiringNew().call(() -> ImpersonationAudit.count()));
        assertEquals(2, QuarkusTransaction.requiringNew().call(() -> SupportAccessAudit.count()));
        assertEquals(0, QuarkusTransaction.requiringNew()
                .call(() -> ImpersonationAudit.count("createdAt < ?1", CUTOFF)));
        assertEquals(0, QuarkusTransaction.requiringNew()
                .call(() -> SupportAccessAudit.count("createdAt < ?1", CUTOFF)));
    }

    private static void insertImpersonation(Instant createdAt) {
        QuarkusTransaction.requiringNew().run(() -> {
            ImpersonationAudit audit = new ImpersonationAudit();
            audit.actorKeycloakId = "admin";
            audit.actorEmail = "admin@hopps.test";
            audit.targetMemberId = 15L;
            audit.targetKeycloakId = "00000000-0000-0000-0000-000000000015";
            audit.targetEmail = "member@hopps.test";
            audit.organizationId = 1L;
            audit.createdAt = createdAt;
            audit.persist();
        });
    }

    private static void insertSupportAccess(Instant createdAt) {
        QuarkusTransaction.requiringNew().run(() -> {
            SupportAccessAudit audit = new SupportAccessAudit();
            audit.actorKeycloakId = "admin";
            audit.actorEmail = "admin@hopps.test";
            audit.organizationId = 1L;
            audit.organizationSlug = "buehnefrei-ev";
            audit.createdAt = createdAt;
            audit.persist();
        });
    }
}
