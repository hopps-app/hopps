package app.hopps.chatbot.hoppler.conversation.api;

import app.hopps.chatbot.hoppler.conversation.repository.ConversationRepository;
import app.hopps.chatbot.hoppler.conversation.service.ConversationTokens;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * The anonymous path over HTTP. Logged-in callers are covered by {@link ChatResourceIdentityTest} and
 * {@code ConversationServiceTest}.
 */
@QuarkusTest
class ChatResourceTest {

    @Inject
    ConversationTokens tokens;

    @Inject
    ConversationRepository conversations;

    @Test
    void anonymousContext() {
        given().when()
                .get("/chat/context")
                .then()
                .statusCode(200)
                .body("anonymous", equalTo(true))
                .body("displayName", nullValue())
                .body("organizationName", nullValue())
                .body("reportKinds", org.hamcrest.Matchers.contains("BUG", "FEATURE", "COMPLAINT"));
    }

    @Test
    void anonymousConversationGetsATokenForItsId() {
        var response = given().contentType("application/json")
                .body("{\"channel\":\"WEBSITE\",\"lang\":\"en\"}")
                .when()
                .post("/chat/conversations")
                .then()
                .statusCode(201)
                .body("conversationToken", notNullValue())
                .extract();
        UUID id = UUID.fromString(response.path("id"));

        assertEquals(id, tokens.verify(response.path("conversationToken")).orElseThrow());
        assertEquals("en", stored(id).lang());
        assertNull(stored(id).userSub());
    }

    @Test
    void languageDefaultsToGerman() {
        UUID id = UUID.fromString(given().contentType("application/json")
                .body("{\"channel\":\"APP\"}")
                .when()
                .post("/chat/conversations")
                .then()
                .statusCode(201)
                .extract()
                .path("id"));

        assertEquals("de", stored(id).lang());
    }

    @Test
    void rejectsMissingChannelAndUnknownLanguage() {
        given().contentType("application/json").body("{}").when().post("/chat/conversations").then().statusCode(400);
        given().contentType("application/json")
                .body("{\"channel\":\"WEBSITE\",\"lang\":\"fr\"}")
                .when()
                .post("/chat/conversations")
                .then()
                .statusCode(400);
        given().contentType("application/json")
                .body("{\"channel\":\"TELEGRAM\"}")
                .when()
                .post("/chat/conversations")
                .then()
                .statusCode(400);
    }

    private record Stored(String lang, String userSub) {
    }

    @Transactional
    Stored stored(UUID id) {
        var conversation = conversations.findById(id);
        return new Stored(conversation.getLang(), conversation.getUserSub());
    }
}
