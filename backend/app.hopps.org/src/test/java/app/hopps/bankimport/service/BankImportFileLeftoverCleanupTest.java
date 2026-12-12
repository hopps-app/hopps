package app.hopps.bankimport.service;

import app.hopps.bankimport.domain.BankAccount;
import app.hopps.bankimport.domain.BankImport;
import app.hopps.bankimport.domain.BankImportStatus;
import app.hopps.shared.infrastructure.storage.FileStorage;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.http.ContentType;
import jakarta.inject.Inject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@QuarkusTest
@TestSecurity(user = "alice@example.test", roles = "user")
@OidcSecurity(claims = {
        @Claim(key = "sub", value = "eb4123a3-b722-4798-9af5-8957f823657a")
})
class BankImportFileLeftoverCleanupTest {

    @Inject
    BankImportFileLeftoverCleanup task;

    @Inject
    FileStorage fileStorage;

    @Test
    @DisplayName("deletes a file no import points to and keeps the files of imports")
    void deletesLeftovers() {
        String leftover = storeFile();
        String referenced = storeFile();
        createImport(referenced);

        task.prune(Instant.now().plus(Duration.ofDays(2)));

        assertFalse(fileStorage.exists(leftover));
        assertTrue(fileStorage.exists(referenced));
    }

    @Test
    @DisplayName("keeps a file stored within the last day, whose import may not be committed yet")
    void keepsRecentFiles() {
        String recent = storeFile();

        task.prune(Instant.now());

        assertTrue(fileStorage.exists(recent));
    }

    private String storeFile() {
        String key = ImportFileStorageService.KEY_PREFIX + "/test/" + UUID.randomUUID() + "/umsaetze.csv";
        fileStorage.put(key, "Datum;Betrag\n".getBytes(StandardCharsets.UTF_8), "text/csv");
        return key;
    }

    private void createImport(String fileKey) {
        Long accountId = given().contentType(ContentType.JSON)
                .body(Map.of("name", "Girokonto " + UUID.randomUUID()))
                .post("/bankaccounts")
                .then()
                .statusCode(201)
                .extract()
                .jsonPath()
                .getLong("id");
        QuarkusTransaction.requiringNew().run(() -> {
            BankAccount account = BankAccount.findById(accountId);
            BankImport job = new BankImport();
            job.setOrganization(account.getOrganization());
            job.setBankAccount(account);
            job.setFileName("umsaetze.csv");
            job.setFileSize(13);
            job.setFileSha256("0".repeat(64));
            job.setS3FileKey(fileKey);
            job.setImportedBy("alice@example.test");
            job.setStatus(BankImportStatus.COMPLETED);
            job.setFinishedAt(Instant.now());
            job.persist();
        });
    }
}
