package app.hopps.chatbot.hoppler.faq;

import app.hopps.chatbot.hoppler.knowledge.KnowledgeCatalog;
import app.hopps.chatbot.hoppler.shared.domain.ConversationChannel;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The FAQ editor's endpoints over HTTP: the role, the rules, the history and that the chat reads a change at once. */
@QuarkusTest
@TestSecurity(user = "team", roles = "admin")
@OidcSecurity(claims = @Claim(key = "email", value = "team@hopps.app"))
class AdminFaqResourceTest {

    @Inject
    KnowledgeCatalog catalog;

    /** An id no other test uses, so the tests do not depend on each other. */
    private static String newId() {
        return "test-" + UUID.randomUUID().toString().substring(0, 8);
    }

    private static Map<String, Object> body(String id, String question, String answerDe) {
        var body = new java.util.HashMap<String, Object>();
        body.put("id", id);
        body.put("topic", "BOMMEL");
        body.put("question", question);
        body.put("variants", List.of("Eine andere Frage dazu"));
        body.put("channels", List.of());
        body.put("answerDe", answerDe);
        body.put("answerEn", "English answer");
        return body;
    }

    private ValidatableResponse post(Map<String, Object> body) {
        return given().contentType(ContentType.JSON).body(body).post("/admin/faq").then();
    }

    @Test
    void theStartingSetIsInTheDatabase() {
        given().get("/admin/faq")
                .then()
                .statusCode(200)
                .body("size()", greaterThanOrEqualTo(50))
                .body("find { it.id == 'was-ist-hopps' }.answerDe", not(nullValue()));
    }

    @Test
    void aNewEntryIsSavedAndTheChatUsesItAtOnce() {
        String id = newId();

        post(body(id, "Zweitesquarkelfrage " + id, "Die Antwort.")).statusCode(201)
                .body("id", equalTo(id))
                .body("active", equalTo(true))
                .body("updatedBy", equalTo("team@hopps.app"))
                .body("answerEn", equalTo("English answer"));

        var offered = catalog.faq(id, ConversationChannel.APP);
        assertTrue(offered.isPresent());
        assertTrue(offered.get().answerIn("de").orElseThrow().equals("Die Antwort."));
        assertTrue(catalog.index(ConversationChannel.APP).faqIds().contains(id));
    }

    @Test
    void withoutAnIdTheServiceMakesOne() {
        var entry = body(null, "Frage ohne Kennung " + newId(), "Antwort.");
        entry.remove("id");

        String id = post(entry).statusCode(201).extract().path("id");

        assertTrue(id.matches("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}"), id);
        assertTrue(catalog.faq(id, ConversationChannel.APP).isPresent());
    }

    @Test
    void aBlankIdIsTreatedAsNoId() {
        var entry = body(" ", "Frage mit leerer Kennung " + newId(), "Antwort.");

        String id = post(entry).statusCode(201).extract().path("id");

        assertTrue(id.matches("[0-9a-f-]{36}"), id);
    }

    @Test
    void anIdCanBeUsedOnce() {
        String id = newId();
        post(body(id, "Erste Frage " + id, "Antwort.")).statusCode(201);

        post(body(id, "Andere Frage " + id, "Antwort.")).statusCode(400).body(containsString("exists already"));
    }

    @Test
    void theRulesAreChecked() {
        post(body("Gross Geschrieben", "Frage", "Antwort")).statusCode(400).body(containsString("lower case"));
        post(body(newId(), " ", "Antwort")).statusCode(400).body(containsString("question"));
        post(body(newId(), "Frage ohne Antwort", " ")).statusCode(400).body(containsString("German answer"));
        post(body(newId(), "Frage mit intern", "Das ist intern abgestimmt.")).statusCode(400)
                .body(containsString("internal"));
        post(body(newId(), "Frage mit Adresse", "Schreib an max@example.org")).statusCode(400)
                .body(containsString("internal"));
    }

    @Test
    void theRouterListMayNotGrowPastItsBudget() {
        String id = newId();
        // faq-index-max-tokens is 6000, about four characters each; one question of this size breaks it alone
        post(body(id, "Wort ".repeat(6000), "Antwort.")).statusCode(400).body(containsString("tokens"));

        assertFalse(catalog.faq(id, ConversationChannel.APP).isPresent());
    }

    @Test
    void anEntryCanBeChangedAndTheHistoryKeepsBothStates() {
        String id = newId();
        post(body(id, "Alte Frage " + id, "Alte Antwort.")).statusCode(201);

        given().contentType(ContentType.JSON)
                .body(body("ignored", "Neue Frage " + id, "Neue Antwort."))
                .put("/admin/faq/" + id)
                .then()
                .statusCode(200)
                .body("id", equalTo(id))
                .body("question", equalTo("Neue Frage " + id))
                .body("answerDe", equalTo("Neue Antwort."));

        assertTrue(catalog.faq(id, ConversationChannel.APP)
                .orElseThrow()
                .answerIn("de")
                .orElseThrow()
                .equals("Neue Antwort."));
        given().get("/admin/faq/" + id + "/history")
                .then()
                .statusCode(200)
                .body("action", contains("UPDATE", "CREATE"))
                .body("changedBy", contains("team@hopps.app", "team@hopps.app"))
                .body("[0].before", containsString("Alte Antwort."))
                .body("[0].after", containsString("Neue Antwort."))
                .body("[1].before", nullValue());
    }

    @Test
    void aWithdrawnEntryIsNotAnsweredWithAndCanComeBack() {
        String id = newId();
        post(body(id, "Frage " + id, "Antwort.")).statusCode(201);

        given().delete("/admin/faq/" + id).then().statusCode(200).body("active", equalTo(false));
        assertFalse(catalog.faq(id, ConversationChannel.APP).isPresent());
        given().get("/admin/faq?active=false&q=" + id).then().body("id", contains(id));
        given().get("/admin/faq?active=true&q=" + id).then().body("$", hasSize(0));

        given().post("/admin/faq/" + id + "/restore").then().statusCode(200).body("active", equalTo(true));
        assertTrue(catalog.faq(id, ConversationChannel.APP).isPresent());
        given().get("/admin/faq/" + id + "/history").then().body("action", contains("RESTORE", "WITHDRAW", "CREATE"));
    }

    @Test
    void anUnknownEntryIsNotFound() {
        given().delete("/admin/faq/gibt-es-nicht").then().statusCode(404);
        given().post("/admin/faq/gibt-es-nicht/restore").then().statusCode(404);
        given().get("/admin/faq/gibt-es-nicht/history").then().statusCode(404);
        given().contentType(ContentType.JSON)
                .body(body("x", "Frage", "Antwort"))
                .put("/admin/faq/gibt-es-nicht")
                .then()
                .statusCode(404);
    }

    @Test
    void theListFiltersByTopicAndText() {
        String id = newId();
        post(body(id, "Besonderswort" + id, "Antwort.")).statusCode(201);

        given().get("/admin/faq?topic=BOMMEL&q=besonderswort" + id).then().body("id", contains(id));
        given().get("/admin/faq?topic=LOGIN&q=besonderswort" + id).then().body("$", hasSize(0));
    }
}
