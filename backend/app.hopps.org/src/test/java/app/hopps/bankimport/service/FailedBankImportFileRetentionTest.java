package app.hopps.bankimport.service;

import app.hopps.bankimport.domain.BankAccount;
import app.hopps.bankimport.domain.BankImport;
import app.hopps.bankimport.domain.BankImportStatus;
import app.hopps.shared.infrastructure.storage.FileStorage;
import app.hopps.shared.retention.RetentionConfig;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.http.ContentType;
import jakarta.inject.Inject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Runs with the period of 30 days set for the test profile in {@code application.properties}.
 */
@QuarkusTest
@TestSecurity(user = "alice@example.test", roles = "user")
@OidcSecurity(claims = {
        @Claim(key = "sub", value = "eb4123a3-b722-4798-9af5-8957f823657a")
})
class FailedBankImportFileRetentionTest {

    private static final Instant NOW = Instant.now();
    private static final Instant OLD = NOW.minus(Duration.ofDays(31));

    @Inject
    FailedBankImportFileRetention task;

    @Inject
    FileStorage fileStorage;

    private Long accountId;

    @BeforeEach
    void createAccount() {
        accountId = given().contentType(ContentType.JSON)
                .body(Map.of("name", "Girokonto " + UUID.randomUUID()))
                .post("/bankaccounts")
                .then()
                .statusCode(201)
                .extract()
                .jsonPath()
                .getLong("id");
    }

    @Test
    @DisplayName("deletes the file of a failed import after the period and keeps the import")
    void deletesFileOfOldFailedImport() {
        Long failed = createImport(BankImportStatus.FAILED, OLD);
        String key = fileKey(failed);

        assertTrue(task.prune(NOW).orElseThrow().deleted() >= 1);

        assertFalse(fileStorage.exists(key));
        BankImport job = load(failed);
        assertNull(job.getS3FileKey());
        assertEquals("umsaetze.csv", job.getFileName());
        assertEquals("alice@example.test", job.getImportedBy());
        assertEquals("Spalte Betrag fehlt", job.getFailureReason());
    }

    @Test
    @DisplayName("keeps the file of a recently failed import and of imports with movements")
    void keepsOtherFiles() {
        Long recentFailed = createImport(BankImportStatus.FAILED, NOW.minus(Duration.ofDays(29)));
        Long completed = createImport(BankImportStatus.COMPLETED, OLD);
        Long partial = createImport(BankImportStatus.PARTIAL, OLD);

        task.prune(NOW);

        assertTrue(fileStorage.exists(fileKey(recentFailed)));
        assertTrue(fileStorage.exists(fileKey(completed)));
        assertTrue(fileStorage.exists(fileKey(partial)));
    }

    @Test
    @DisplayName("deletes nothing when the period is not set")
    void notSet() {
        Long failed = createImport(BankImportStatus.FAILED, OLD);
        FailedBankImportFileRetention notSet = new FailedBankImportFileRetention();
        notSet.retentionConfig = new RetentionConfig() {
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

        assertEquals(Optional.empty(), notSet.prune(NOW));
        assertTrue(fileStorage.exists(fileKey(failed)));
    }

    private Long createImport(BankImportStatus status, Instant finishedAt) {
        String key = "bank-imports/test/" + UUID.randomUUID() + "/umsaetze.csv";
        fileStorage.put(key, "Datum;Betrag\n".getBytes(StandardCharsets.UTF_8), "text/csv");
        return QuarkusTransaction.requiringNew().call(() -> {
            BankAccount account = BankAccount.findById(accountId);
            BankImport job = new BankImport();
            job.setOrganization(account.getOrganization());
            job.setBankAccount(account);
            job.setFileName("umsaetze.csv");
            job.setFileSize(13);
            job.setFileSha256("0".repeat(64));
            job.setS3FileKey(key);
            job.setImportedBy("alice@example.test");
            job.setStatus(status);
            job.setFinishedAt(finishedAt);
            if (status == BankImportStatus.FAILED) {
                job.setFailureReason("Spalte Betrag fehlt");
            }
            job.persist();
            return job.id;
        });
    }

    private String fileKey(Long importId) {
        return load(importId).getS3FileKey();
    }

    private static BankImport load(Long importId) {
        return QuarkusTransaction.requiringNew().call(() -> BankImport.<BankImport> findById(importId));
    }
}
