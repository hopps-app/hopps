package app.hopps.chatbot.hoppler;

import io.quarkus.test.junit.QuarkusTest;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.not;

/**
 * The generated OpenAPI document is the source of the Hoppler API client, so it must list the Hoppler endpoints and
 * nothing of the WhatsApp parts or the internal API.
 */
@QuarkusTest
class OpenApiTest {

    @Test
    void listsHopplerEndpointsOnly() {
        given().accept("application/json")
                .when()
                .get("/q/openapi")
                .then()
                .statusCode(200)
                .body("paths", hasKey("/chat/context"))
                .body("paths", hasKey("/chat/conversations"))
                .body("paths", not(hasKey("/webhooks/whatsapp")))
                .body("paths", not(hasKey("/internal/invitations")))
                .body("paths", not(hasKey("/debug/chat")))
                .body("paths", not(hasKey("/debug/chat/messages")))
                .body("paths", not(hasKey("/debug/chat/connection")))
                .body("paths", not(hasKey("/debug/chat/outbox")));
    }
}
