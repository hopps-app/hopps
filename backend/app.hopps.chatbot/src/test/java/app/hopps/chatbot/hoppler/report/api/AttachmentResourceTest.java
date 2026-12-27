package app.hopps.chatbot.hoppler.report.api;

import app.hopps.chatbot.hoppler.report.repository.ReportAttachmentRepository;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.response.Response;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/** The screenshot upload over HTTP: validation, ownership and the hand-over to the report. */
@QuarkusTest
class AttachmentResourceTest {

    @Inject
    ReportAttachmentRepository attachments;

    private record Started(UUID id, String token) {
    }

    private static Started start() {
        Response response = given().contentType("application/json")
                .body("{\"channel\":\"WEBSITE\",\"lang\":\"de\"}")
                .post("/chat/conversations");
        return new Started(UUID.fromString(response.path("id")), response.path("conversationToken"));
    }

    private static byte[] image(String format, int width, int height) throws IOException {
        var out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), format, out);
        return out.toByteArray();
    }

    private static Response upload(Started conversation, String token, byte[] bytes) {
        return given().header("X-Hoppler-Conversation", token == null ? "" : token)
                .multiPart("conversationId", conversation.id().toString())
                .multiPart("file", "shot.png", bytes)
                .post("/chat/attachments");
    }

    @Test
    void aScreenshotIsStoredAsPngForTheConversation() throws IOException {
        Started conversation = start();

        Response response = upload(conversation, conversation.token(), image("jpg", 100, 50));

        response.then().statusCode(201);
        assertEquals(100, (int) response.path("width"));
        assertEquals(50, (int) response.path("height"));
        var stored = attachments.findById(UUID.fromString(response.path("id")));
        assertEquals("image/png", stored.getContentType());
        assertEquals(conversation.id(), stored.getConversationId());
        assertNull(stored.getReportId());
        assertEquals(conversation.id().toString(), stored.getUploadedBy());
    }

    @Test
    void filesThatAreNoImagesAreRejected() {
        Started conversation = start();

        upload(conversation, conversation.token(), "kein Bild, nur Text".getBytes()).then().statusCode(400);
        upload(conversation, conversation.token(), new byte[0]).then().statusCode(400);
    }

    @Test
    void aFileOverFiveMegabytesIsRejected() {
        Started conversation = start();
        byte[] big = new byte[5 * 1024 * 1024 + 1];

        upload(conversation, conversation.token(), big).then().statusCode(400);
    }

    @Test
    void aFourthScreenshotIsRefused() throws IOException {
        Started conversation = start();
        for (int i = 0; i < 3; i++) {
            upload(conversation, conversation.token(), image("png", 10, 10)).then().statusCode(201);
        }

        upload(conversation, conversation.token(), image("png", 10, 10)).then().statusCode(429);
    }

    @Test
    void aStrangersConversationIsNotFound() throws IOException {
        Started conversation = start();

        upload(conversation, "anderer-token", image("png", 10, 10)).then().statusCode(404);
    }

    @Test
    @Transactional
    void theReportTakesTheScreenshotsOfItsConversationOnce() throws IOException {
        Started conversation = start();
        String screenshot = upload(conversation, conversation.token(), image("png", 10, 10)).path("id");
        String body = "{\"conversationId\":\"" + conversation.id() + "\",\"type\":\"BUG\",\"topic\":\"RECEIPTS\","
                + "\"title\":\"Upload geht nicht\",\"description\":\"Nichts passiert.\",\"attachmentIds\":[\""
                + screenshot + "\"]}";

        Response sent = given().contentType("application/json")
                .header("X-Hoppler-Conversation", conversation.token())
                .body(body)
                .post("/chat/reports");

        sent.then().statusCode(201);
        assertEquals(UUID.fromString(sent.path("id")),
                attachments.findById(UUID.fromString(screenshot)).getReportId());
        given().contentType("application/json")
                .header("X-Hoppler-Conversation", conversation.token())
                .body(body)
                .post("/chat/reports")
                .then()
                .statusCode(400);
    }

    @Test
    void aScreenshotOfAnotherConversationIsRefused() throws IOException {
        Started mine = start();
        Started other = start();
        String screenshot = upload(other, other.token(), image("png", 10, 10)).path("id");
        assertNotNull(screenshot);

        given().contentType("application/json")
                .header("X-Hoppler-Conversation", mine.token())
                .body("{\"conversationId\":\"" + mine.id() + "\",\"type\":\"BUG\",\"topic\":\"RECEIPTS\","
                        + "\"title\":\"Upload geht nicht\",\"description\":\"Nichts passiert.\",\"attachmentIds\":[\""
                        + screenshot + "\"]}")
                .post("/chat/reports")
                .then()
                .statusCode(400);
    }
}
