package app.hopps.chatbot.hoppler.report.api;

import app.hopps.chatbot.hoppler.report.domain.Report;
import app.hopps.chatbot.hoppler.report.domain.ReportSource;
import app.hopps.chatbot.hoppler.report.repository.ReportRepository;
import app.hopps.chatbot.hoppler.shared.domain.ReportType;
import app.hopps.chatbot.hoppler.shared.domain.Topic;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.equalTo;

/** "My reports" over HTTP: only the caller's own reports, with the answer of the team for a question. */
@QuarkusTest
class MyReportResourceTest {

    @Inject
    ReportRepository reports;

    UUID store(String sub, ReportType type, String title, Instant createdAt) {
        return QuarkusTransaction.requiringNew().call(() -> {
            var report = new Report(type, Topic.RECEIPTS, title, "Beschreibung", ReportSource.LOGIN, createdAt);
            report.setReporter("Name", "mail@example.org", "Verein", 1L, sub);
            reports.persist(report);
            return report.getId();
        });
    }

    void answer(UUID id, String text) {
        QuarkusTransaction.requiringNew()
                .run(
                        () -> reports.findById(id).answer(null, text, "team@example.org", Instant.now()));
    }

    @Test
    @TestSecurity(user = "list-user")
    @OidcSecurity(claims = @Claim(key = "sub", value = "list-user"))
    void theListHoldsOnlyTheCallersReportsNewestFirst() {
        String me = "list-user";
        Instant now = Instant.now();
        store(me, ReportType.BUG, "Älter", now.minusSeconds(60));
        store("someone-else", ReportType.BUG, "Fremd", now);
        store(me, ReportType.FEATURE, "Neuer", now);

        given().get("/chat/reports/mine").then().statusCode(200).body("title", contains("Neuer", "Älter"));
    }

    @Test
    @TestSecurity(user = "answer-user")
    @OidcSecurity(claims = @Claim(key = "sub", value = "answer-user"))
    void aTextAnswerIsShownWithTheQuestion() {
        UUID id = store("answer-user", ReportType.QUESTION, "Wie geht das?", Instant.now());
        answer(id, "So geht das.");

        given().get("/chat/reports/mine/" + id).then().statusCode(200).body("answer", equalTo("So geht das."));
        given().get("/chat/reports/mine").then().body("find { it.id == '" + id + "' }.answered", equalTo(true));
    }

    @Test
    @TestSecurity(user = "plain-user")
    @OidcSecurity(claims = @Claim(key = "sub", value = "plain-user"))
    void aReportWithoutAnswerHasNone() {
        UUID id = store("plain-user", ReportType.BUG, "Kaputt", Instant.now());

        given().get("/chat/reports/mine/" + id).then().statusCode(200).body("answer", nullValue());
    }

    @Test
    @TestSecurity(user = "me-too")
    @OidcSecurity(claims = @Claim(key = "sub", value = "me-too"))
    void aReportOfSomeoneElseIsNotFound() {
        UUID id = store("owner", ReportType.BUG, "Gehört mir nicht", Instant.now());

        given().get("/chat/reports/mine/" + id).then().statusCode(404);
    }

    @Test
    void anonymousCallersAreRefused() {
        given().get("/chat/reports/mine").then().statusCode(401);
        given().get("/chat/reports/mine/" + UUID.randomUUID()).then().statusCode(401);
    }

    @Test
    @TestSecurity(user = "nobody")
    @OidcSecurity(claims = @Claim(key = "sub", value = "nobody"))
    void aPersonWithoutReportsGetsAnEmptyList() {
        given().get("/chat/reports/mine").then().statusCode(200).body("", hasSize(0));
    }
}
