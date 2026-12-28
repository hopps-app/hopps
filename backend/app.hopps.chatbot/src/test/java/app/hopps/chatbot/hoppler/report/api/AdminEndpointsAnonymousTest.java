package app.hopps.chatbot.hoppler.report.api;

import io.quarkus.test.junit.QuarkusTest;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static io.restassured.RestAssured.given;

/** Without a login the admin routes answer 401, not 403 and not data. */
@QuarkusTest
class AdminEndpointsAnonymousTest {

    @Test
    void theAdminRoutesNeedALogin() {
        UUID id = UUID.randomUUID();
        given().get("/admin/reports").then().statusCode(401);
        given().get("/admin/reports/summary").then().statusCode(401);
        given().get("/admin/reports/counts").then().statusCode(401);
        given().get("/admin/reports/export.csv").then().statusCode(401);
        given().get("/admin/reports/" + id).then().statusCode(401);
        given().delete("/admin/reports/" + id).then().statusCode(401);
        given().contentType("application/json")
                .body("{\"text\":\"x\"}")
                .post("/admin/reports/" + id + "/answer")
                .then()
                .statusCode(401);
        given().get("/admin/questions/stats").then().statusCode(401);
        given().get("/admin/questions").then().statusCode(401);
        given().get("/admin/faq").then().statusCode(401);
        given().get("/admin/faq/similar?q=bommel").then().statusCode(401);
    }
}
