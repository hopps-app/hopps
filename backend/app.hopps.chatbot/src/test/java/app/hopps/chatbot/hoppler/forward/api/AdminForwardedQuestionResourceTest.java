package app.hopps.chatbot.hoppler.forward.api;

import app.hopps.chatbot.hoppler.forward.domain.ForwardedQuestion;
import app.hopps.chatbot.hoppler.report.domain.ReportSource;
import app.hopps.chatbot.hoppler.forward.domain.QuestionStatus;
import app.hopps.chatbot.hoppler.forward.repository.ForwardedQuestionRepository;
import app.hopps.chatbot.hoppler.forward.repository.QuestionStatusChangeRepository;
import app.hopps.chatbot.hoppler.shared.domain.Topic;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.response.Response;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The team's report endpoints over HTTP: the role, the filters, the status, deleting, screenshots and the export. */
@QuarkusTest
@TestSecurity(user = "team", roles = "admin")
@OidcSecurity(claims = @Claim(key = "email", value = "team@hopps.app"))
class AdminForwardedQuestionResourceTest {

    @Inject
    ForwardedQuestionRepository reports;

    @Inject
    QuestionStatusChangeRepository history;

    /** A word no other test uses, to find only the reports of one test. */
    private static String marker() {
        return "m" + UUID.randomUUID().toString().replace("-", "");
    }

    private ForwardedQuestion create(String org, Topic topic, String title, String description) {
        return QuarkusTransaction.requiringNew().call(() -> {
            var report = new ForwardedQuestion(topic, title, description, ReportSource.LOGIN, Instant.now());
            report.setReporter("Anna", "anna@example.org", org, 7L, "sub-anna");
            reports.persist(report);
            return report;
        });
    }

    // Role

    @Test
    @TestSecurity(user = "someone", roles = "user")
    void everyRouteRefusesACallerWithoutTheAdminRole() {
        UUID id = UUID.randomUUID();
        given().get("/admin/forwarded-questions").then().statusCode(403);
        given().get("/admin/forwarded-questions/summary").then().statusCode(403);
        given().get("/admin/forwarded-questions/counts").then().statusCode(403);
        given().get("/admin/forwarded-questions/export.csv").then().statusCode(403);
        given().get("/admin/forwarded-questions/" + id).then().statusCode(403);
        given().contentType("application/json")
                .body("{\"text\":\"x\"}")
                .post("/admin/forwarded-questions/" + id + "/answer")
                .then()
                .statusCode(403);
        given().contentType("application/json")
                .body("{\"status\":\"DONE\"}")
                .patch("/admin/forwarded-questions/" + id + "/status")
                .then()
                .statusCode(403);
        given().delete("/admin/forwarded-questions/" + id).then().statusCode(403);
        given().get("/admin/questions/stats").then().statusCode(403);
        given().get("/admin/questions").then().statusCode(403);
    }

    // List and filters

    @Test
    void theListFiltersByTopicStatusAndSource() {
        String m = marker();
        create("Verein " + m, Topic.RECEIPTS, "Upload " + m, "Nichts passiert");
        create("Verein " + m, Topic.RECEIPTS, "Wunsch " + m, "Export als PDF");
        ForwardedQuestion login = create("Verein " + m, Topic.LOGIN, "Login " + m, "Kein Zugang");

        given().queryParam("org", m).get("/admin/forwarded-questions").then().statusCode(200).body("total", equalTo(3));
        given().queryParam("org", m)
                .queryParam("topic", "RECEIPTS")
                .get("/admin/forwarded-questions")
                .then()
                .body("total",
                        equalTo(2));
        given().queryParam("org", m)
                .queryParam("topic", "LOGIN")
                .get("/admin/forwarded-questions")
                .then()
                .body("total", equalTo(1))
                .body("items[0].id", equalTo(login.getId().toString()));
        given().queryParam("org", m)
                .queryParam("status", "DONE")
                .get("/admin/forwarded-questions")
                .then()
                .body("total",
                        equalTo(0));
        given().queryParam("org", m)
                .queryParam("source", "WEBSITE")
                .get("/admin/forwarded-questions")
                .then()
                .body("total",
                        equalTo(0));
        given().queryParam("org", m)
                .queryParam("source", "LOGIN")
                .get("/admin/forwarded-questions")
                .then()
                .body("total",
                        equalTo(3));
    }

    @Test
    void theVereinSearchIgnoresCaseAndTakesWildcardsLiterally() {
        String m = marker();
        create("Sportverein " + m, Topic.OTHER, "Eins " + m, "x");

        given().queryParam("org", m.toUpperCase()).get("/admin/forwarded-questions").then().body("total", equalTo(1));
        given().queryParam("org", "sport")
                .queryParam("q", m)
                .get("/admin/forwarded-questions")
                .then()
                .body("total",
                        equalTo(1));
        given().queryParam("org", "%")
                .queryParam("q", m)
                .get("/admin/forwarded-questions")
                .then()
                .body("total", equalTo(0));
        given().queryParam("org", "_")
                .queryParam("q", m)
                .get("/admin/forwarded-questions")
                .then()
                .body("total", equalTo(0));
    }

    @Test
    void theTextSearchLooksAtTitleAndDescription() {
        String m = marker();
        create("Verein " + m, Topic.OTHER, "Im Titel " + m, "x");
        create("Verein " + m, Topic.OTHER, "Titel", "In der Beschreibung " + m);

        given().queryParam("q", m).get("/admin/forwarded-questions").then().body("total", equalTo(2));
        given().queryParam("q", "im titel " + m).get("/admin/forwarded-questions").then().body("total", equalTo(1));
        given().queryParam("q", "in der beschreibung " + m)
                .get("/admin/forwarded-questions")
                .then()
                .body("total",
                        equalTo(1));
    }

    @Test
    void theDateRangeIncludesBothDays() {
        String m = marker();
        create("Verein " + m, Topic.OTHER, "Heute " + m, "x");
        String today = java.time.LocalDate.now(java.time.ZoneOffset.UTC).toString();
        String yesterday = java.time.LocalDate.now(java.time.ZoneOffset.UTC).minusDays(1).toString();

        given().queryParam("q", m)
                .queryParam("from", today)
                .queryParam("to", today)
                .get("/admin/forwarded-questions")
                .then()
                .body("total", equalTo(1));
        given().queryParam("q", m)
                .queryParam("to", yesterday)
                .get("/admin/forwarded-questions")
                .then()
                .body("total",
                        equalTo(0));
    }

    @Test
    void aDayThatIsNoDayIsRefused() {
        given().queryParam("from", "gestern").get("/admin/forwarded-questions").then().statusCode(400);
        given().queryParam("to", "2026-13-40").get("/admin/forwarded-questions/summary").then().statusCode(400);
        given().queryParam("from", "2026-12-20T00:00:00.000Z")
                .get("/admin/forwarded-questions/export.csv")
                .then()
                .statusCode(400);
    }

    @Test
    void theListIsPagedAndSorted() {
        String m = marker();
        create("Verein " + m, Topic.OTHER, "B " + m, "x");
        create("Verein " + m, Topic.OTHER, "A " + m, "x");
        create("Verein " + m, Topic.OTHER, "C " + m, "x");

        given().queryParam("q", m)
                .queryParam("sort", "title,asc")
                .queryParam("size", 2)
                .get("/admin/forwarded-questions")
                .then()
                .body("total", equalTo(3))
                .body("items", hasSize(2))
                .body("items[0].title", equalTo("A " + m))
                .body("items[1].title", equalTo("B " + m));
        given().queryParam("q", m)
                .queryParam("sort", "title,asc")
                .queryParam("size", 2)
                .queryParam("page", 1)
                .get("/admin/forwarded-questions")
                .then()
                .body("items", hasSize(1))
                .body("items[0].title", equalTo("C " + m));
        given().queryParam("q", m)
                .queryParam("sort", "title,desc")
                .get("/admin/forwarded-questions")
                .then()
                .body("items[0].title", equalTo("C " + m));
    }

    @Test
    void anInvalidPageSizeOrSortIsRefused() {
        given().queryParam("size", 0).get("/admin/forwarded-questions").then().statusCode(400);
        given().queryParam("size", 101).get("/admin/forwarded-questions").then().statusCode(400);
        given().queryParam("page", -1).get("/admin/forwarded-questions").then().statusCode(400);
        given().queryParam("sort", "password,asc").get("/admin/forwarded-questions").then().statusCode(400);
        given().queryParam("sort", "title,sideways").get("/admin/forwarded-questions").then().statusCode(400);
    }

    @Test
    void aListEntryShowsTheContact() {
        String m = marker();
        ForwardedQuestion report = create("Verein " + m, Topic.OTHER, "Mit Bild " + m, "x");

        given().queryParam("q", m)
                .get("/admin/forwarded-questions")
                .then()
                .body("items[0].reporterName", equalTo("Anna"))
                .body("items[0].reporterOrgName", equalTo("Verein " + m))
                .body("items[0].reporterEmail", equalTo("anna@example.org"))
                .body("items[0].status", equalTo("NEW"));
    }

    // Summary

    @Test
    void theSummaryCountsByTopicAndStatus() {
        String m = marker();
        create("Verein " + m, Topic.RECEIPTS, "Eins " + m, "x");
        create("Verein " + m, Topic.RECEIPTS, "Zwei " + m, "x");
        ForwardedQuestion done = create("Verein " + m, Topic.LOGIN, "Drei " + m, "x");
        given().contentType("application/json")
                .body("{\"status\":\"DONE\"}")
                .patch("/admin/forwarded-questions/" + done.getId() + "/status")
                .then()
                .statusCode(200);

        Response response = given().queryParam("org", m).get("/admin/forwarded-questions/summary");

        response.then()
                .statusCode(200)
                .body("total", equalTo(3))
                .body("totalsByStatus.NEW", equalTo(2))
                .body("totalsByStatus.IN_PROGRESS", equalTo(0))
                .body("totalsByStatus.DONE", equalTo(1))
                .body("cells", hasSize(2));
        assertEquals(2, (int) response.path("cells.find { it.topic == 'RECEIPTS' }.count"));
        assertEquals(1, (int) response.path("cells.find { it.topic == 'LOGIN' }.count"));
    }

    // Detail and status

    @Test
    void theDetailHasContactAndHistory() {
        String m = marker();
        ForwardedQuestion report = create("Verein " + m, Topic.OTHER, "Detail " + m, "Beschreibung");

        given().get("/admin/forwarded-questions/" + report.getId())
                .then()
                .statusCode(200)
                .body("title", equalTo("Detail " + m))
                .body("reporterName", equalTo("Anna"))
                .body("reporterOrgId", equalTo(7))
                .body("hasConversation", equalTo(false))
                .body("history", hasSize(0))
                .body("doneAt", nullValue());
    }

    @Test
    void aMissingReportAnswers404() {
        UUID id = UUID.randomUUID();
        given().get("/admin/forwarded-questions/" + id).then().statusCode(404);
        given().contentType("application/json")
                .body("{\"status\":\"DONE\"}")
                .patch("/admin/forwarded-questions/" + id + "/status")
                .then()
                .statusCode(404);
        given().delete("/admin/forwarded-questions/" + id).then().statusCode(404);
    }

    @Test
    void theStatusMovesThroughTheStepsAndKeepsTheHistory() {
        ForwardedQuestion report = create("Verein " + marker(), Topic.OTHER, "Status", "x");
        String path = "/admin/forwarded-questions/" + report.getId() + "/status";

        given().contentType("application/json")
                .body("{\"status\":\"IN_PROGRESS\"}")
                .patch(path)
                .then()
                .statusCode(200)
                .body("status", equalTo("IN_PROGRESS"))
                .body("doneAt", nullValue());
        given().contentType("application/json")
                .body("{\"status\":\"DONE\"}")
                .patch(path)
                .then()
                .statusCode(200)
                .body("status", equalTo("DONE"))
                .body("history", hasSize(2));
        given().contentType("application/json")
                .body("{\"status\":\"NEW\"}")
                .patch(path)
                .then()
                .statusCode(200)
                .body("status", equalTo("NEW"))
                .body("doneAt", nullValue())
                .body("history", hasSize(3))
                .body("history[0].fromStatus", equalTo("NEW"))
                .body("history[0].toStatus", equalTo("IN_PROGRESS"))
                .body("history[0].changedBy", equalTo("team@hopps.app"))
                .body("history[2].fromStatus", equalTo("DONE"))
                .body("history[2].toStatus", equalTo("NEW"));
    }

    @Test
    void doneSetsTheTimeAndTheSameStatusAgainWritesNoHistory() {
        ForwardedQuestion report = create("Verein " + marker(), Topic.OTHER, "Erledigt", "x");
        String path = "/admin/forwarded-questions/" + report.getId() + "/status";

        given().contentType("application/json")
                .body("{\"status\":\"DONE\"}")
                .patch(path)
                .then()
                .statusCode(200)
                .body("doneAt", org.hamcrest.Matchers.notNullValue());
        given().contentType("application/json")
                .body("{\"status\":\"DONE\"}")
                .patch(path)
                .then()
                .statusCode(200)
                .body("history", hasSize(1));
    }

    @Test
    void aMissingOrUnknownStatusIsRefused() {
        ForwardedQuestion report = create("Verein " + marker(), Topic.OTHER, "Status", "x");
        String path = "/admin/forwarded-questions/" + report.getId() + "/status";

        given().contentType("application/json").body("{}").patch(path).then().statusCode(400);
        given().contentType("application/json")
                .body("{\"status\":\"ARCHIVED\"}")
                .patch(path)
                .then()
                .statusCode(400);
    }

    // Delete

    @Test
    void deletingRemovesTheReportAndItsHistory() {
        ForwardedQuestion report = create("Verein " + marker(), Topic.OTHER, "Weg", "x");
        given().contentType("application/json")
                .body("{\"status\":\"DONE\"}")
                .patch("/admin/forwarded-questions/" + report.getId() + "/status")
                .then()
                .statusCode(200);

        given().delete("/admin/forwarded-questions/" + report.getId()).then().statusCode(204);

        given().get("/admin/forwarded-questions/" + report.getId()).then().statusCode(404);
        assertNull(QuarkusTransaction.requiringNew().call(() -> reports.findById(report.getId())));
        assertEquals(0, (long) QuarkusTransaction.requiringNew()
                .call(() -> (long) history.listByQuestion(report.getId()).size()));
    }

    // CSV

    @Test
    void theExportIsACsvForExcelWithTheFilteredReports() {
        String m = marker();
        ForwardedQuestion report = create("Verein " + m, Topic.RECEIPTS, "=HYPERLINK(\"x\") " + m,
                "Zeile eins;\nZeile zwei");
        create("Anderer " + m, Topic.LOGIN, "Wunsch " + m, "x");

        Response response = given().queryParam("q", m)
                .queryParam("topic", "RECEIPTS")
                .get("/admin/forwarded-questions/export.csv");

        response.then()
                .statusCode(200)
                .contentType(containsString("text/csv"))
                .header("Content-Disposition", containsString("hoppler-fragen-"))
                .header("Content-Disposition", containsString(".csv"));
        byte[] bytes = response.asByteArray();
        assertEquals((byte) 0xEF, bytes[0]);
        assertEquals((byte) 0xBB, bytes[1]);
        assertEquals((byte) 0xBF, bytes[2]);
        String csv = new String(bytes, StandardCharsets.UTF_8);
        assertTrue(csv.startsWith("\uFEFFid;created_at;topic;status;title;description;source;name;verein;"));
        assertTrue(csv.contains(report.getId().toString()));
        assertTrue(csv.contains("\"'=HYPERLINK(\"\"x\"\") " + m + "\""), csv);
        assertTrue(csv.contains("\"Zeile eins;\nZeile zwei\""), csv);
        assertEquals(2, csv.split("\r\n").length, "header and one report");
        assertNotNull(response.header("Content-Disposition"));
    }

    @Test
    void theExportOfNothingIsJustTheHeader() {
        Response response = given().queryParam("q", marker()).get("/admin/forwarded-questions/export.csv");

        response.then().statusCode(200);
        assertEquals(1, new String(response.asByteArray(), StandardCharsets.UTF_8).split("\r\n").length);
    }

    // Answering a forwarded question

    private String faqEntry() {
        return given().contentType("application/json")
                .body(java.util.Map.of("topic", "OTHER", "question", "Frage " + marker(), "variants", List.of(),
                        "channels", List.of("APP"), "answerDe", "Die Antwort."))
                .post("/admin/faq")
                .then()
                .statusCode(201)
                .extract()
                .path("id");
    }

    private ForwardedQuestion question() {
        return create("Verein", Topic.OTHER, "Ist hopps kostenlos?", "ist hopps umsonst??");
    }

    private io.restassured.response.Response answer(UUID id, String body) {
        return given().contentType("application/json").body(body).post("/admin/forwarded-questions/" + id + "/answer");
    }

    @Test
    void aQuestionIsAnsweredByAFaqEntryWithoutCopyingTheText() {
        ForwardedQuestion report = question();
        String entry = faqEntry();

        answer(report.getId(), "{\"faqEntryId\":\"" + entry + "\"}").then()
                .statusCode(200)
                .body("status", org.hamcrest.Matchers.equalTo("DONE"))
                .body("answerFaqEntryId", org.hamcrest.Matchers.equalTo(entry))
                .body("answerText", org.hamcrest.Matchers.nullValue())
                .body("answeredBy", org.hamcrest.Matchers.equalTo("team@hopps.app"))
                .body("answeredAt", org.hamcrest.Matchers.notNullValue())
                .body("history[0].toStatus", org.hamcrest.Matchers.equalTo("DONE"))
                .body("doneAt", org.hamcrest.Matchers.notNullValue());
    }

    @Test
    void aQuestionIsAnsweredByATextOnlyForIt() {
        ForwardedQuestion report = question();

        answer(report.getId(), "{\"text\":\"  Ja, hopps ist kostenlos.  \"}").then()
                .statusCode(200)
                .body("status", org.hamcrest.Matchers.equalTo("DONE"))
                .body("answerText", org.hamcrest.Matchers.equalTo("Ja, hopps ist kostenlos."))
                .body("answerFaqEntryId", org.hamcrest.Matchers.nullValue());
    }

    @Test
    void aQuestionIsAnsweredOnce() {
        ForwardedQuestion report = question();
        answer(report.getId(), "{\"text\":\"Erste Antwort.\"}").then().statusCode(200);

        answer(report.getId(), "{\"text\":\"Zweite Antwort.\"}").then()
                .statusCode(409)
                .body("code", org.hamcrest.Matchers.equalTo("ALREADY_ANSWERED"));
        given().get("/admin/forwarded-questions/" + report.getId())
                .then()
                .body("answerText", org.hamcrest.Matchers.equalTo("Erste Antwort."));
    }

    @Test
    void exactlyOneWayOfAnsweringIsGiven() {
        ForwardedQuestion report = question();
        String entry = faqEntry();

        answer(report.getId(), "{}").then().statusCode(400);
        answer(report.getId(), "{\"text\":\"  \"}").then().statusCode(400);
        answer(report.getId(), "{\"faqEntryId\":\"" + entry + "\",\"text\":\"x\"}").then().statusCode(400);
        answer(report.getId(), "{\"text\":\"" + "a".repeat(5001) + "\"}").then().statusCode(400);
        given().get("/admin/forwarded-questions/" + report.getId())
                .then()
                .body("status", org.hamcrest.Matchers.equalTo("NEW"));
    }

    @Test
    void theFaqEntryHasToExistAndBeActive() {
        ForwardedQuestion report = question();
        String entry = faqEntry();
        given().delete("/admin/faq/" + entry).then().statusCode(200);

        answer(report.getId(), "{\"faqEntryId\":\"" + entry + "\"}").then().statusCode(400);
        answer(report.getId(), "{\"faqEntryId\":\"gibt-es-nicht\"}").then().statusCode(404);
    }

    @Test
    void aMissingQuestionCannotBeAnswered() {
        answer(UUID.randomUUID(), "{\"text\":\"x\"}").then().statusCode(404);
    }

    @Test
    void theCountsShowWhatWaitsForTheTeam() {
        long newBefore = ((Number) given().get("/admin/forwarded-questions/counts").path("newQuestions")).longValue();
        long openBefore = ((Number) given().get("/admin/forwarded-questions/counts").path("openQuestions")).longValue();
        ForwardedQuestion report = question();

        given().get("/admin/forwarded-questions/counts")
                .then()
                .body("newQuestions", org.hamcrest.Matchers.equalTo((int) newBefore + 1))
                .body("openQuestions", org.hamcrest.Matchers.equalTo((int) openBefore + 1));

        answer(report.getId(), "{\"text\":\"Antwort.\"}").then().statusCode(200);

        given().get("/admin/forwarded-questions/counts")
                .then()
                .body("newQuestions", org.hamcrest.Matchers.equalTo((int) newBefore))
                .body("openQuestions", org.hamcrest.Matchers.equalTo((int) openBefore));
    }
}
