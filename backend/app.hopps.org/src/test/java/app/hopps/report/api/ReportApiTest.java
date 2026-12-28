package app.hopps.report.api;

import app.hopps.report.domain.ReportSource;
import app.hopps.report.domain.ReportType;
import app.hopps.report.domain.Topic;
import app.hopps.report.model.ReportContact;
import app.hopps.report.model.ReportInput;
import app.hopps.report.service.ReportService;
import app.hopps.shared.bootstrap.TestdataBootstrapper;
import app.hopps.shared.security.InternalApiFilter;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.response.Response;
import jakarta.inject.Inject;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;

/** Reports of the team: sending and reading one's own, the internal API of the chatbot, and the admin routes. */
@QuarkusTest
class ReportApiTest {

    private static final String TOKEN = "dev-internal-token";
    private static final String ALICE_SUB = "eb4123a3-b722-4798-9af5-8957f823657a";

    @Inject
    Flyway flyway;

    @Inject
    TestdataBootstrapper testdataBootstrapper;

    @Inject
    ReportService reports;

    @BeforeEach
    void setup() {
        flyway.clean();
        flyway.migrate();
        testdataBootstrapper.loadTestdata();
    }

    private static byte[] png() throws IOException {
        var out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(8, 6, BufferedImage.TYPE_INT_RGB), "png", out);
        return out.toByteArray();
    }

    private static String body(String title, String extra) {
        return "{\"type\":\"BUG\",\"topic\":\"RECEIPTS\",\"title\":\"" + title
                + "\",\"description\":\"Nichts passiert.\"" + extra + "}";
    }

    private Response send(String body) {
        return given().contentType("application/json").body(body).post("/reports");
    }

    // The person's own reports

    @Test
    @TestSecurity(user = "alice@example.test")
    @OidcSecurity(claims = @Claim(key = "sub", value = ALICE_SUB))
    void aMemberSendsAReportAndFindsItInTheirList() {
        Response created = send(body("Upload geht nicht", ",\"clientMeta\":{\"route\":\"/receipts\"}"));

        created.then().statusCode(201).body("id", notNullValue());
        String id = created.path("id");
        given().get("/reports/mine")
                .then()
                .statusCode(200)
                .body("", hasSize(1))
                .body("[0].id", equalTo(id))
                .body("[0].status", equalTo("NEW"))
                .body("[0].type", equalTo("BUG"));
        given().get("/reports/mine/" + id)
                .then()
                .statusCode(200)
                .body("title", equalTo("Upload geht nicht"))
                .body("description", equalTo("Nichts passiert."));
    }

    @Test
    @TestSecurity(user = "alice@example.test")
    @OidcSecurity(claims = @Claim(key = "sub", value = ALICE_SUB))
    void aReportOfSomeoneElseIsNotFound() {
        UUID other = QuarkusTransaction.requiringNew()
                .call(() -> reports.store(
                        new ReportInput(ReportType.BUG, Topic.OTHER, "Fremd", "Text", null, null, null),
                        new ReportContact(ReportSource.LOGIN, "Bob", "bob@example.test", null, null, "someone-else")));

        given().get("/reports/mine/" + other).then().statusCode(404);
        given().get("/reports/mine").then().statusCode(200).body("", hasSize(0));
    }

    @Test
    @TestSecurity(user = "alice@example.test")
    @OidcSecurity(claims = @Claim(key = "sub", value = ALICE_SUB))
    void brokenLimitsAreRejected() {
        send(body("ab", "")).then().statusCode(400);
        send(body("x".repeat(141), "")).then().statusCode(400);
        send("{\"title\":\"x\"}").then().statusCode(400);
        String four = "\"" + UUID.randomUUID() + "\"";
        send(body("Upload geht nicht", ",\"attachmentIds\":[" + String.join(",", four, four, four, four) + "]"))
                .then()
                .statusCode(400);
        send(body("Upload geht nicht", ",\"attachmentIds\":[\"" + UUID.randomUUID() + "\"]")).then().statusCode(400);
    }

    @Test
    @TestSecurity(user = "alice@example.test")
    @OidcSecurity(claims = @Claim(key = "sub", value = ALICE_SUB))
    void aScreenshotIsUploadedOnceAndTakenByOneReport() throws IOException {
        Response upload = given().multiPart("file", "shot.png", png(), "image/png").post("/reports/attachments");
        upload.then().statusCode(201).body("width", equalTo(8)).body("height", equalTo(6));
        String shot = upload.path("id");

        send(body("Mit Bild", ",\"attachmentIds\":[\"" + shot + "\"]")).then().statusCode(201);

        send(body("Nochmal", ",\"attachmentIds\":[\"" + shot + "\"]")).then().statusCode(400);
        given().delete("/reports/attachments/" + shot).then().statusCode(404);
    }

    @Test
    @TestSecurity(user = "alice@example.test")
    @OidcSecurity(claims = @Claim(key = "sub", value = ALICE_SUB))
    void anUnusedScreenshotCanBeRemoved() throws IOException {
        String shot = given().multiPart("file", "shot.png", png(), "image/png")
                .post("/reports/attachments")
                .path("id");

        given().delete("/reports/attachments/" + shot).then().statusCode(204);
        given().delete("/reports/attachments/" + shot).then().statusCode(404);
    }

    @Test
    @TestSecurity(user = "alice@example.test")
    @OidcSecurity(claims = @Claim(key = "sub", value = ALICE_SUB))
    void aFileThatIsNoImageIsRejected() {
        given().multiPart("file", "shot.png", "kein bild".getBytes(), "image/png")
                .post("/reports/attachments")
                .then()
                .statusCode(400);
    }

    @Test
    void anonymousCallersAreRefused() {
        send(body("Upload geht nicht", "")).then().statusCode(401);
        given().get("/reports/mine").then().statusCode(401);
    }

    // The chatbot

    @Test
    void theInternalApiNeedsTheToken() {
        given().contentType("application/json").body("{}").post("/internal/reports").then().statusCode(401);
        given().header(InternalApiFilter.HEADER, "wrong")
                .contentType("application/json")
                .body("{}")
                .post("/internal/reports")
                .then()
                .statusCode(401);
    }

    @Test
    void theChatbotForwardsAReportOfAWebsiteVisitor() {
        Response created = given().header(InternalApiFilter.HEADER, TOKEN)
                .contentType("application/json")
                .body("{\"type\":\"FEATURE\",\"topic\":\"LOGIN\",\"title\":\"Wunsch\",\"description\":\"Mehr bitte\","
                        + "\"source\":\"WEBSITE\",\"name\":\"Anna\",\"email\":\"anna@example.org\"}")
                .post("/internal/reports");

        created.then().statusCode(201).body("id", notNullValue());
    }

    @Test
    void theChatbotKeepsScreenshotsPerConversationUntilTheReportTakesThem() throws IOException {
        UUID conversation = UUID.randomUUID();
        Response upload = given().header(InternalApiFilter.HEADER, TOKEN)
                .multiPart("conversationId", conversation.toString())
                .multiPart("file", "shot.png", png(), "image/png")
                .post("/internal/reports/attachments");
        upload.then().statusCode(201);
        String shot = upload.path("id");

        List<String> waiting = given().header(InternalApiFilter.HEADER, TOKEN)
                .queryParam("conversationId", conversation)
                .get("/internal/reports/attachments")
                .jsonPath()
                .getList("$");
        org.junit.jupiter.api.Assertions.assertEquals(List.of(shot), waiting);

        given().header(InternalApiFilter.HEADER, TOKEN)
                .contentType("application/json")
                .body("{\"type\":\"BUG\",\"topic\":\"OTHER\",\"title\":\"Mit Bild\",\"description\":\"Text\","
                        + "\"source\":\"WEBSITE\",\"conversationId\":\"" + conversation + "\",\"attachmentIds\":[\""
                        + shot + "\"]}")
                .post("/internal/reports")
                .then()
                .statusCode(201);
        given().header(InternalApiFilter.HEADER, TOKEN)
                .queryParam("conversationId", conversation)
                .get("/internal/reports/attachments")
                .then()
                .body("", hasSize(0));
    }

    // The team

    @Test
    @TestSecurity(user = "team", roles = "admin")
    void theTeamListsChangesAndDeletesReports() {
        UUID id = QuarkusTransaction.requiringNew()
                .call(() -> reports.store(
                        new ReportInput(ReportType.COMPLAINT, Topic.OTHER, "Beschwerde", "Text", null, null, null),
                        ReportContact.anonymousWebsite()));

        given().get("/admin/reports/counts").then().statusCode(200).body("newReports", equalTo(1));
        given().get("/admin/reports").then().statusCode(200).body("total", equalTo(1));
        given().contentType("application/json")
                .body("{\"status\":\"DONE\"}")
                .patch("/admin/reports/" + id + "/status")
                .then()
                .statusCode(200)
                .body("status", equalTo("DONE"))
                .body("history", hasSize(1));
        given().get("/admin/reports/export.csv").then().statusCode(200);
        given().delete("/admin/reports/" + id).then().statusCode(204);
        given().get("/admin/reports/" + id).then().statusCode(404);
    }

    @Test
    @TestSecurity(user = "someone", roles = "user")
    void everyAdminRouteRefusesACallerWithoutTheAdminRole() {
        given().get("/admin/reports").then().statusCode(403);
        given().get("/admin/reports/counts").then().statusCode(403);
        given().delete("/admin/reports/" + UUID.randomUUID()).then().statusCode(403);
    }
}
