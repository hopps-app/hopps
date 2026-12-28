package app.hopps.chatbot.hoppler.report.api;

import app.hopps.chatbot.org.client.dto.OrgReportRequest;
import app.hopps.chatbot.org.service.OrgReportGateway;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import org.junit.jupiter.api.BeforeEach;
import org.mockito.ArgumentCaptor;
import io.restassured.response.Response;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.junit.jupiter.api.Assertions.assertNull;

/** The report endpoint over HTTP, against the real database. */
@QuarkusTest
class ReportResourceTest {

    @InjectMock
    OrgReportGateway orgReports;

    private final UUID created = UUID.randomUUID();

    @BeforeEach
    void orgStoresReports() {
        when(orgReports.submit(any())).thenReturn(created);
    }

    private OrgReportRequest forwarded() {
        var captor = ArgumentCaptor.forClass(OrgReportRequest.class);
        verify(orgReports).submit(captor.capture());
        return captor.getValue();
    }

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
    void aWebsiteVisitorSendsTheDraftWithTheirContact() {
        Started conversation = start();

        Response response = submit(conversation.token(), body(conversation.id().toString(),
                ",\"contact\":{\"name\":\"Anna\",\"organization\":\"Verein\",\"email\":\"anna@example.org\"},"
                        + "\"clientMeta\":{\"route\":\"/preise\"}"));

        response.then().statusCode(201);
        assertEquals(created.toString(), response.path("id"));
        var request = forwarded();
        assertEquals("WEBSITE", request.source());
        assertEquals("Anna", request.name());
        assertEquals("Verein", request.organizationName());
        assertEquals("anna@example.org", request.email());
        assertEquals(conversation.id(), request.conversationId());
        assertEquals("/preise", request.clientMeta().get("route"));
        assertNull(request.userSub());
    }

    @Test
    void thePlainFormNeedsNoConversation() {
        submit(null, body(null, "")).then().statusCode(201);

        assertNull(forwarded().conversationId());
    }

    @Test
    void aFilledHoneypotAnswers201AndStoresNothing() {
        submit(null, body(null, ",\"honeypot\":\"http://spam\"")).then().statusCode(201);

        verify(orgReports, never()).submit(any());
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
        String four = "\"" + UUID.randomUUID() + "\"";
        submit(null, body(null, ",\"attachmentIds\":[" + String.join(",", four, four, four, four) + "]")).then()
                .statusCode(400);
        submit(null, body(null, "").replace("\"BUG\"", "\"QUESTION\"")).then().statusCode(400);
        submit(null, "{\"title\":\"x\"}").then().statusCode(400);
    }
}
