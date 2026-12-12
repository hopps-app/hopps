package app.hopps.member.service;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Runs with the period of 90 days set for the test profile in {@code application.properties}.
 */
@QuarkusTest
class MemberActivityRetentionTest {

    /** Member 15 of the test data, a member of buehnefrei-ev. */
    private static final long MEMBER_ID = 15L;

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 12);

    /** Oldest day kept: today and the 89 days before it. */
    private static final LocalDate CUTOFF = TODAY.minusDays(89);

    @Inject
    MemberActivityRetention task;

    @Inject
    EntityManager entityManager;

    @BeforeEach
    void clearActivity() {
        QuarkusTransaction.requiringNew()
                .run(() -> entityManager.createNativeQuery("delete from member_activity_day").executeUpdate());
    }

    @Test
    @DisplayName("keeps the day at the cutoff and deletes the days before it")
    void deletesOlderThanThePeriod() {
        insertActivity(TODAY);
        insertActivity(CUTOFF);
        insertActivity(CUTOFF.minusDays(1));
        insertActivity(CUTOFF.minusDays(300));

        Instant noon = TODAY.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant();
        assertEquals(2, task.prune(noon).orElseThrow().deleted());

        assertTrue(exists(TODAY));
        assertTrue(exists(CUTOFF));
        assertFalse(exists(CUTOFF.minusDays(1)));
        assertFalse(exists(CUTOFF.minusDays(300)));
    }

    private void insertActivity(LocalDate day) {
        QuarkusTransaction.requiringNew()
                .run(() -> entityManager.createNativeQuery(
                        "insert into member_activity_day (member_id, activity_date, active_seconds) "
                                + "values (:member, :day, 60)")
                        .setParameter("member", MEMBER_ID)
                        .setParameter("day", day)
                        .executeUpdate());
    }

    private boolean exists(LocalDate day) {
        return QuarkusTransaction.requiringNew()
                .call(() -> ((Number) entityManager
                        .createNativeQuery("select count(*) from member_activity_day "
                                + "where member_id = :member and activity_date = :day")
                        .setParameter("member", MEMBER_ID)
                        .setParameter("day", day)
                        .getSingleResult()).longValue() > 0);
    }
}
