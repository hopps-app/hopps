package app.hopps.member.service;

import app.hopps.shared.retention.RetentionConfig;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Without a period both tasks return before touching the database; the repository and the entities are never called.
 */
class RetentionNotSetTest {

    private static final RetentionConfig NOT_SET = new RetentionConfig() {
        @Override
        public Optional<Duration> memberActivity() {
            return Optional.empty();
        }

        @Override
        public Optional<Duration> adminAccessLog() {
            return Optional.empty();
        }

        @Override
        public Optional<Duration> failedBankImportFiles() {
            return Optional.empty();
        }

        @Override
        public Optional<Duration> invitations() {
            return Optional.empty();
        }
    };

    @Test
    @DisplayName("member activity deletes nothing when its period is not set")
    void memberActivityNotSet() {
        MemberActivityRetention task = new MemberActivityRetention();
        task.retentionConfig = NOT_SET;

        assertEquals(Optional.empty(), task.prune(Instant.now()));
    }

    @Test
    @DisplayName("admin access logs delete nothing when their period is not set")
    void adminAccessLogNotSet() {
        AdminAccessLogRetention task = new AdminAccessLogRetention();
        task.retentionConfig = NOT_SET;

        assertEquals(Optional.empty(), task.prune(Instant.now()));
    }
}
