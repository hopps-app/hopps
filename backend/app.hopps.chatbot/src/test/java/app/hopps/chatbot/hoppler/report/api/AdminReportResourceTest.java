package app.hopps.chatbot.hoppler.report.api;

import app.hopps.chatbot.hoppler.report.domain.Report;
import app.hopps.chatbot.hoppler.report.domain.ReportAttachment;
import app.hopps.chatbot.hoppler.report.domain.ReportSource;
import app.hopps.chatbot.hoppler.report.domain.ReportStatus;
import app.hopps.chatbot.hoppler.report.repository.ReportAttachmentRepository;
import app.hopps.chatbot.hoppler.report.repository.ReportRepository;
import app.hopps.chatbot.hoppler.report.repository.ReportStatusChangeRepository;
import app.hopps.chatbot.hoppler.shared.domain.ReportType;
import app.hopps.chatbot.hoppler.shared.domain.Topic;
import app.hopps.chatbot.hoppler.shared.storage.FileStorage;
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
class AdminReportResourceTest {

    @Inject
    ReportRepository reports;

    @Inject
    ReportAttachmentRepository attachments;

    @Inject
    ReportStatusChangeRepository history;

    @Inject
    FileStorage storage;

    /** A word no other test uses, to find only the reports of one test. */
    private static String marker() {
        return "m" + UUID.randomUUID().toString().replace("-", "");
    }

    private Report create(String org, ReportType type, Topic topic, String title, String description) {
        return QuarkusTransaction.requiringNew().call(() -> {
            var report = new Report(type, topic, title, description, ReportSource.LOGIN, Instant.now());
            report.setReporter("Anna", "anna@example.org", org, 7L, "sub-anna");
            reports.persist(report);
            return report;
        });
    }

    private ReportAttachment attach(Report report, byte[] image) {
        UUID conversation = UUID.fromString(given().contentType("application/json")
                .body("{\"channel\":\"WEBSITE\",\"lang\":\"de\"}")
                .post("/chat/conversations")
                .path("id"));
        String key = "attachments/test/" + UUID.randomUUID() + ".png";
        storage.put(key, image, "image/png");
        return QuarkusTransaction.requiringNew().call(() -> {
            var attachment = new ReportAttachment(conversation, key, "image/png", image.length, 4, 3, "test",
                    Instant.now());
            attachment.attachTo(report.getId());
            attachments.persist(attachment);
            return attachment;
        });
    }

    // Role

    @Test
    @TestSecurity(user = "someone", roles = "user")
    void everyRouteRefusesACallerWithoutTheAdminRole() {
        UUID id = UUID.randomUUID();
        given().get("/admin/reports").then().statusCode(403);
        given().get("/admin/reports/summary").then().statusCode(403);
        given().get("/admin/reports/counts").then().statusCode(403);
        given().get("/admin/reports/export.csv").then().statusCode(403);
        given().get("/admin/reports/" + id).then().statusCode(403);
        given().contentType("application/json")
                .body("{\"text\":\"x\"}")
                .post("/admin/reports/" + id + "/answer")
                .then()
                .statusCode(403);
        given().contentType("application/json")
                .body("{\"status\":\"DONE\"}")
                .patch("/admin/reports/" + id + "/status")
                .then()
                .statusCode(403);
        given().delete("/admin/reports/" + id).then().statusCode(403);
        given().get("/admin/reports/" + id + "/attachments/" + id).then().statusCode(403);
        given().get("/admin/questions/stats").then().statusCode(403);
        given().get("/admin/questions").then().statusCode(403);
    }

    // List and filters

    @Test
    void theListFiltersByTypeTopicStatusAndSource() {
        String m = marker();
        Report bug = create("Verein " + m, ReportType.BUG, Topic.RECEIPTS, "Upload " + m, "Nichts passiert");
        create("Verein " + m, ReportType.FEATURE, Topic.RECEIPTS, "Wunsch " + m, "Export als PDF");
        create("Verein " + m, ReportType.BUG, Topic.LOGIN, "Login " + m, "Kein Zugang");

        given().queryParam("org", m).get("/admin/reports").then().statusCode(200).body("total", equalTo(3));
        given().queryParam("org", m)
                .queryParam("type", "BUG")
                .get("/admin/reports")
                .then()
                .body("total",
                        equalTo(2));
        given().queryParam("org", m)
                .queryParam("topic", "RECEIPTS")
                .get("/admin/reports")
                .then()
                .body("total",
                        equalTo(2));
        given().queryParam("org", m)
                .queryParam("type", "BUG")
                .queryParam("topic", "RECEIPTS")
                .get("/admin/reports")
                .then()
                .body("total", equalTo(1))
                .body("items[0].id",
                        equalTo(bug.getId().toString()));
        given().queryParam("org", m)
                .queryParam("status", "DONE")
                .get("/admin/reports")
                .then()
                .body("total",
                        equalTo(0));
        given().queryParam("org", m)
                .queryParam("source", "WEBSITE")
                .get("/admin/reports")
                .then()
                .body("total",
                        equalTo(0));
        given().queryParam("org", m)
                .queryParam("source", "LOGIN")
                .get("/admin/reports")
                .then()
                .body("total",
                        equalTo(3));
    }

    @Test
    void theVereinSearchIgnoresCaseAndTakesWildcardsLiterally() {
        String m = marker();
        create("Sportverein " + m, ReportType.BUG, Topic.OTHER, "Eins " + m, "x");

        given().queryParam("org", m.toUpperCase()).get("/admin/reports").then().body("total", equalTo(1));
        given().queryParam("org", "sport")
                .queryParam("q", m)
                .get("/admin/reports")
                .then()
                .body("total",
                        equalTo(1));
        given().queryParam("org", "%").queryParam("q", m).get("/admin/reports").then().body("total", equalTo(0));
        given().queryParam("org", "_").queryParam("q", m).get("/admin/reports").then().body("total", equalTo(0));
    }

    @Test
    void theTextSearchLooksAtTitleAndDescription() {
        String m = marker();
        create("Verein " + m, ReportType.BUG, Topic.OTHER, "Im Titel " + m, "x");
        create("Verein " + m, ReportType.BUG, Topic.OTHER, "Titel", "In der Beschreibung " + m);

        given().queryParam("q", m).get("/admin/reports").then().body("total", equalTo(2));
        given().queryParam("q", "im titel " + m).get("/admin/reports").then().body("total", equalTo(1));
        given().queryParam("q", "in der beschreibung " + m)
                .get("/admin/reports")
                .then()
                .body("total",
                        equalTo(1));
    }

    @Test
    void theDateRangeIncludesBothDays() {
        String m = marker();
        create("Verein " + m, ReportType.BUG, Topic.OTHER, "Heute " + m, "x");
        String today = java.time.LocalDate.now(java.time.ZoneOffset.UTC).toString();
        String yesterday = java.time.LocalDate.now(java.time.ZoneOffset.UTC).minusDays(1).toString();

        given().queryParam("q", m)
                .queryParam("from", today)
                .queryParam("to", today)
                .get("/admin/reports")
                .then()
                .body("total", equalTo(1));
        given().queryParam("q", m)
                .queryParam("to", yesterday)
                .get("/admin/reports")
                .then()
                .body("total",
                        equalTo(0));
    }

    @Test
    void aDayThatIsNoDayIsRefused() {
        given().queryParam("from", "gestern").get("/admin/reports").then().statusCode(400);
        given().queryParam("to", "2026-13-40").get("/admin/reports/summary").then().statusCode(400);
        given().queryParam("from", "2026-12-20T00:00:00.000Z")
                .get("/admin/reports/export.csv")
                .then()
                .statusCode(400);
    }

    @Test
    void theListIsPagedAndSorted() {
        String m = marker();
        create("Verein " + m, ReportType.BUG, Topic.OTHER, "B " + m, "x");
        create("Verein " + m, ReportType.BUG, Topic.OTHER, "A " + m, "x");
        create("Verein " + m, ReportType.BUG, Topic.OTHER, "C " + m, "x");

        given().queryParam("q", m)
                .queryParam("sort", "title,asc")
                .queryParam("size", 2)
                .get("/admin/reports")
                .then()
                .body("total", equalTo(3))
                .body("items", hasSize(2))
                .body("items[0].title", equalTo("A " + m))
                .body("items[1].title", equalTo("B " + m));
        given().queryParam("q", m)
                .queryParam("sort", "title,asc")
                .queryParam("size", 2)
                .queryParam("page", 1)
                .get("/admin/reports")
                .then()
                .body("items", hasSize(1))
                .body("items[0].title", equalTo("C " + m));
        given().queryParam("q", m)
                .queryParam("sort", "title,desc")
                .get("/admin/reports")
                .then()
                .body("items[0].title", equalTo("C " + m));
    }

    @Test
    void anInvalidPageSizeOrSortIsRefused() {
        given().queryParam("size", 0).get("/admin/reports").then().statusCode(400);
        given().queryParam("size", 101).get("/admin/reports").then().statusCode(400);
        given().queryParam("page", -1).get("/admin/reports").then().statusCode(400);
        given().queryParam("sort", "password,asc").get("/admin/reports").then().statusCode(400);
        given().queryParam("sort", "title,sideways").get("/admin/reports").then().statusCode(400);
    }

    @Test
    void aListEntryShowsTheContactAndTheNumberOfScreenshots() {
        String m = marker();
        Report report = create("Verein " + m, ReportType.BUG, Topic.OTHER, "Mit Bild " + m, "x");
        attach(report, new byte[] { 1, 2, 3 });

        given().queryParam("q", m)
                .get("/admin/reports")
                .then()
                .body("items[0].reporterName", equalTo("Anna"))
                .body("items[0].reporterOrgName", equalTo("Verein " + m))
                .body("items[0].reporterEmail", equalTo("anna@example.org"))
                .body("items[0].attachmentCount", equalTo(1))
                .body("items[0].status", equalTo("NEW"));
    }

    // Summary

    @Test
    void theSummaryCountsByTypeTopicAndStatus() {
        String m = marker();
        create("Verein " + m, ReportType.BUG, Topic.RECEIPTS, "Eins " + m, "x");
        create("Verein " + m, ReportType.BUG, Topic.RECEIPTS, "Zwei " + m, "x");
        Report done = create("Verein " + m, ReportType.FEATURE, Topic.LOGIN, "Drei " + m, "x");
        given().contentType("application/json")
                .body("{\"status\":\"DONE\"}")
                .patch("/admin/reports/" + done.getId() + "/status")
                .then()
                .statusCode(200);

        Response response = given().queryParam("org", m).get("/admin/reports/summary");

        response.then()
                .statusCode(200)
                .body("total", equalTo(3))
                .body("totalsByStatus.NEW", equalTo(2))
                .body("totalsByStatus.IN_PROGRESS", equalTo(0))
                .body("totalsByStatus.DONE", equalTo(1))
                .body("cells", hasSize(2));
        assertEquals(2, (int) response.path("cells.find { it.type == 'BUG' && it.topic == 'RECEIPTS' }.count"));
        assertEquals(1, (int) response.path("cells.find { it.type == 'FEATURE' && it.topic == 'LOGIN' }.count"));
    }

    // Detail and status

    @Test
    void theDetailHasContactScreenshotsAndHistory() {
        String m = marker();
        Report report = create("Verein " + m, ReportType.BUG, Topic.OTHER, "Detail " + m, "Beschreibung");
        ReportAttachment image = attach(report, new byte[] { 1, 2, 3 });

        given().get("/admin/reports/" + report.getId())
                .then()
                .statusCode(200)
                .body("title", equalTo("Detail " + m))
                .body("reporterName", equalTo("Anna"))
                .body("reporterOrgId", equalTo(7))
                .body("hasConversation", equalTo(false))
                .body("attachments", hasSize(1))
                .body("attachments[0].id", equalTo(image.getId().toString()))
                .body("attachments[0].width", equalTo(4))
                .body("history", hasSize(0))
                .body("doneAt", nullValue());
    }

    @Test
    void aMissingReportAnswers404() {
        UUID id = UUID.randomUUID();
        given().get("/admin/reports/" + id).then().statusCode(404);
        given().contentType("application/json")
                .body("{\"status\":\"DONE\"}")
                .patch("/admin/reports/" + id + "/status")
                .then()
                .statusCode(404);
        given().delete("/admin/reports/" + id).then().statusCode(404);
    }

    @Test
    void theStatusMovesThroughTheStepsAndKeepsTheHistory() {
        Report report = create("Verein " + marker(), ReportType.BUG, Topic.OTHER, "Status", "x");
        String path = "/admin/reports/" + report.getId() + "/status";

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
        Report report = create("Verein " + marker(), ReportType.BUG, Topic.OTHER, "Erledigt", "x");
        String path = "/admin/reports/" + report.getId() + "/status";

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
        Report report = create("Verein " + marker(), ReportType.BUG, Topic.OTHER, "Status", "x");
        String path = "/admin/reports/" + report.getId() + "/status";

        given().contentType("application/json").body("{}").patch(path).then().statusCode(400);
        given().contentType("application/json")
                .body("{\"status\":\"ARCHIVED\"}")
                .patch(path)
                .then()
                .statusCode(400);
    }

    // Delete

    @Test
    void deletingRemovesTheReportItsScreenshotsAndItsHistory() {
        Report report = create("Verein " + marker(), ReportType.BUG, Topic.OTHER, "Weg", "x");
        ReportAttachment image = attach(report, new byte[] { 1, 2, 3 });
        given().contentType("application/json")
                .body("{\"status\":\"DONE\"}")
                .patch("/admin/reports/" + report.getId() + "/status")
                .then()
                .statusCode(200);
        assertTrue(storage.exists(image.getStorageKey()));

        given().delete("/admin/reports/" + report.getId()).then().statusCode(204);

        given().get("/admin/reports/" + report.getId()).then().statusCode(404);
        assertNull(QuarkusTransaction.requiringNew().call(() -> reports.findById(report.getId())));
        assertNull(QuarkusTransaction.requiringNew().call(() -> attachments.findById(image.getId())));
        assertEquals(0, (long) QuarkusTransaction.requiringNew()
                .call(() -> (long) history.listByReport(report.getId()).size()));
        assertFalse(storage.exists(image.getStorageKey()));
    }

    // Screenshots

    @Test
    void aScreenshotIsStreamedWithoutCaching() {
        Report report = create("Verein " + marker(), ReportType.BUG, Topic.OTHER, "Bild", "x");
        byte[] bytes = { 1, 2, 3, 4, 5 };
        ReportAttachment image = attach(report, bytes);

        Response response = given().get("/admin/reports/" + report.getId() + "/attachments/" + image.getId());

        response.then()
                .statusCode(200)
                .contentType("image/png")
                .header("Cache-Control",
                        containsString("no-store"));
        assertEquals(bytes.length, response.asByteArray().length);
    }

    @Test
    void aScreenshotOfAnotherReportIsNotFound() {
        Report one = create("Verein " + marker(), ReportType.BUG, Topic.OTHER, "Eins", "x");
        Report two = create("Verein " + marker(), ReportType.BUG, Topic.OTHER, "Zwei", "x");
        ReportAttachment image = attach(one, new byte[] { 1 });

        given().get("/admin/reports/" + two.getId() + "/attachments/" + image.getId()).then().statusCode(404);
        given().get("/admin/reports/" + one.getId() + "/attachments/" + UUID.randomUUID()).then().statusCode(404);
    }

    // CSV

    @Test
    void theExportIsACsvForExcelWithTheFilteredReports() {
        String m = marker();
        Report report = create("Verein " + m, ReportType.BUG, Topic.RECEIPTS, "=HYPERLINK(\"x\") " + m,
                "Zeile eins;\nZeile zwei");
        create("Anderer " + m, ReportType.FEATURE, Topic.LOGIN, "Wunsch " + m, "x");
        attach(report, new byte[] { 1 });

        Response response = given().queryParam("q", m).queryParam("type", "BUG").get("/admin/reports/export.csv");

        response.then()
                .statusCode(200)
                .contentType(containsString("text/csv"))
                .header("Content-Disposition", containsString("hoppler-meldungen-"))
                .header("Content-Disposition", containsString(".csv"));
        byte[] bytes = response.asByteArray();
        assertEquals((byte) 0xEF, bytes[0]);
        assertEquals((byte) 0xBB, bytes[1]);
        assertEquals((byte) 0xBF, bytes[2]);
        String csv = new String(bytes, StandardCharsets.UTF_8);
        assertTrue(csv.startsWith("\uFEFFid;created_at;type;topic;status;title;description;source;name;verein;"));
        assertTrue(csv.contains(report.getId().toString()));
        assertTrue(csv.contains("\"'=HYPERLINK(\"\"x\"\") " + m + "\""), csv);
        assertTrue(csv.contains("\"Zeile eins;\nZeile zwei\""), csv);
        assertEquals(2, csv.split("\r\n").length, "header and one report");
        assertNotNull(response.header("Content-Disposition"));
    }

    @Test
    void theExportOfNothingIsJustTheHeader() {
        Response response = given().queryParam("q", marker()).get("/admin/reports/export.csv");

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

    private Report question() {
        return create("Verein", ReportType.QUESTION, Topic.OTHER, "Ist hopps kostenlos?", "ist hopps umsonst??");
    }

    private io.restassured.response.Response answer(UUID id, String body) {
        return given().contentType("application/json").body(body).post("/admin/reports/" + id + "/answer");
    }

    @Test
    void aQuestionIsAnsweredByAFaqEntryWithoutCopyingTheText() {
        Report report = question();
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
        Report report = question();

        answer(report.getId(), "{\"text\":\"  Ja, hopps ist kostenlos.  \"}").then()
                .statusCode(200)
                .body("status", org.hamcrest.Matchers.equalTo("DONE"))
                .body("answerText", org.hamcrest.Matchers.equalTo("Ja, hopps ist kostenlos."))
                .body("answerFaqEntryId", org.hamcrest.Matchers.nullValue());
    }

    @Test
    void aQuestionIsAnsweredOnce() {
        Report report = question();
        answer(report.getId(), "{\"text\":\"Erste Antwort.\"}").then().statusCode(200);

        answer(report.getId(), "{\"text\":\"Zweite Antwort.\"}").then()
                .statusCode(409)
                .body("code", org.hamcrest.Matchers.equalTo("ALREADY_ANSWERED"));
        given().get("/admin/reports/" + report.getId())
                .then()
                .body("answerText", org.hamcrest.Matchers.equalTo("Erste Antwort."));
    }

    @Test
    void exactlyOneWayOfAnsweringIsGiven() {
        Report report = question();
        String entry = faqEntry();

        answer(report.getId(), "{}").then().statusCode(400);
        answer(report.getId(), "{\"text\":\"  \"}").then().statusCode(400);
        answer(report.getId(), "{\"faqEntryId\":\"" + entry + "\",\"text\":\"x\"}").then().statusCode(400);
        answer(report.getId(), "{\"text\":\"" + "a".repeat(5001) + "\"}").then().statusCode(400);
        given().get("/admin/reports/" + report.getId()).then().body("status", org.hamcrest.Matchers.equalTo("NEW"));
    }

    @Test
    void theFaqEntryHasToExistAndBeActive() {
        Report report = question();
        String entry = faqEntry();
        given().delete("/admin/faq/" + entry).then().statusCode(200);

        answer(report.getId(), "{\"faqEntryId\":\"" + entry + "\"}").then().statusCode(400);
        answer(report.getId(), "{\"faqEntryId\":\"gibt-es-nicht\"}").then().statusCode(404);
    }

    @Test
    void onlyAQuestionCanBeAnswered() {
        Report bug = create("Verein", ReportType.BUG, Topic.OTHER, "Fehler", "Es geht nicht.");

        answer(bug.getId(), "{\"text\":\"x\"}").then().statusCode(400);
        answer(UUID.randomUUID(), "{\"text\":\"x\"}").then().statusCode(404);
    }

    @Test
    void theCountsShowWhatWaitsForTheTeam() {
        long newBefore = ((Number) given().get("/admin/reports/counts").path("newReports")).longValue();
        long openBefore = ((Number) given().get("/admin/reports/counts").path("openQuestions")).longValue();
        Report report = question();

        given().get("/admin/reports/counts")
                .then()
                .body("newReports", org.hamcrest.Matchers.equalTo((int) newBefore + 1))
                .body("openQuestions", org.hamcrest.Matchers.equalTo((int) openBefore + 1));

        answer(report.getId(), "{\"text\":\"Antwort.\"}").then().statusCode(200);

        given().get("/admin/reports/counts")
                .then()
                .body("newReports", org.hamcrest.Matchers.equalTo((int) newBefore))
                .body("openQuestions", org.hamcrest.Matchers.equalTo((int) openBefore));
    }
}
