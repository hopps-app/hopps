package app.hopps.chatbot.hoppler.report.api;

import app.hopps.chatbot.hoppler.report.domain.ReportSource;
import app.hopps.chatbot.hoppler.report.repository.ReportRepository;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.response.Response;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** The report endpoint over HTTP, against the real database. */
@QuarkusTest
class ReportResourceTest {

    @Inject
    ReportRepository reports;

    private record Started(UUID id, String token) {
    }

    private Started start() {
        Response response = given().contentType("application/json")
                .body("{\"channel\":\"WEBSITE\",\"lang\":\"de\"}")
                .post("/chat/conversations");
        return new Started(UUID.fromString(response.path("id")), response.path("conversationToken"));
    }

    private static String body(String conversationId, String extra) {
        return "{" + (conversationId == null ? "" : "\"conversationId\":\"" + conversationId + "\",")
                + "\"type\":\"BUG\",\"topic\":\"RECEIPTS\",\"title\":\"Upload geht nicht\","
                + "\"description\":\"Nichts passiert.\"" + extra + "}";
    }

    private Response submit(String token, String body) {
        var request = given().contentType("application/json").body(body);
        if (token != null) {
            request = request.header("X-Hoppler-Conversation", token);
        }
        return request.post("/chat/reports");
    }

    @Test
    @Transactional
    void aWebsiteVisitorSendsTheDraftWithTheirContact() {
        Started conversation = start();

        Response response = submit(conversation.token(), body(conversation.id().toString(),
                ",\"contact\":{\"name\":\"Anna\",\"organization\":\"Verein\",\"email\":\"anna@example.org\"},"
                        + "\"clientMeta\":{\"route\":\"/preise\"}"));

        response.then().statusCode(201);
        var report = reports.findById(UUID.fromString(response.path("id")));
        assertEquals(ReportSource.WEBSITE, report.getSource());
        assertEquals("Anna", report.getReporterName());
        assertEquals("Verein", report.getReporterOrgName());
        assertEquals("anna@example.org", report.getReporterEmail());
        assertEquals(conversation.id(), report.getConversationId());
        assertEquals("{\"route\":\"/preise\"}", report.getClientMeta().replace(" ", ""));
        assertNull(report.getUserSub());
    }

    @Test
    @Transactional
    void thePlainFormNeedsNoConversation() {
        Response response = submit(null, body(null, ""));

        response.then().statusCode(201);
        assertNull(reports.findById(UUID.fromString(response.path("id"))).getConversationId());
    }

    @Test
    void aFilledHoneypotAnswers201AndStoresNothing() {
        long before = reports.count();

        submit(null, body(null, ",\"honeypot\":\"http://spam\"")).then().statusCode(201);

        assertEquals(before, reports.count());
    }

    @Test
    void aStrangersConversationIsNotFound() {
        Started conversation = start();

        submit("anderer-token", body(conversation.id().toString(), "")).then().statusCode(404);
        submit(null, body(UUID.randomUUID().toString(), "")).then().statusCode(404);
    }

    @Test
    void brokenLimitsAndMissingKindsAreRejected() {
        submit(null, body(null, "").replace("Upload geht nicht", "ab")).then().statusCode(400);
        submit(null, body(null, ",\"contact\":{\"email\":\"keine-mail\"}")).then().statusCode(400);
        submit(null, body(null, ",\"attachmentIds\":[\"" + UUID.randomUUID() + "\"]")).then().statusCode(400);
        submit(null, body(null, "").replace("\"BUG\"", "\"QUESTION\"")).then().statusCode(400);
        submit(null, "{\"title\":\"x\"}").then().statusCode(400);
    }
}
