package app.hopps.chatbot.hoppler.question.api;

import app.hopps.chatbot.hoppler.conversation.domain.AnswerKind;
import app.hopps.chatbot.hoppler.question.domain.QuestionLogEntry;
import app.hopps.chatbot.hoppler.question.repository.QuestionLogRepository;
import app.hopps.chatbot.hoppler.shared.domain.ConversationChannel;
import app.hopps.chatbot.hoppler.shared.domain.Topic;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.restassured.response.Response;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** The question statistic for the team over HTTP. */
@QuarkusTest
@TestSecurity(user = "team", roles = "admin")
class AdminQuestionResourceTest {

    @Inject
    QuestionLogRepository log;

    private void ask(Topic topic, AnswerKind kind, String summary) {
        QuarkusTransaction.requiringNew()
                .run(() -> log
                        .persist(new QuestionLogEntry(ConversationChannel.APP, topic, kind, null, summary,
                                Instant.now())));
    }

    private static int questions(Response response, String topic) {
        Integer value = response.path("topics.find { it.topic == '" + topic + "' }.questions");
        return value == null ? 0 : value;
    }

    private static int unanswered(Response response, String topic) {
        Integer value = response.path("topics.find { it.topic == '" + topic + "' }.unanswered");
        return value == null ? 0 : value;
    }

    @Test
    @TestSecurity(user = "someone", roles = "user")
    void aCallerWithoutTheAdminRoleIsRefused() {
        given().get("/admin/questions/stats").then().statusCode(403);
        given().get("/admin/questions").then().statusCode(403);
    }

    @Test
    void theStatsCountQuestionsAndUnansweredOnesPerTopic() {
        Response before = given().get("/admin/questions/stats");
        ask(Topic.SETUP, AnswerKind.FAQ, "Wie lege ich einen Verein an?");
        ask(Topic.SETUP, AnswerKind.UNKNOWN, "Kann hopps Mitgliedsbeitraege einziehen?");
        ask(Topic.SETUP, AnswerKind.UNKNOWN, "Gibt es eine Schnittstelle zu DATEV?");

        Response after = given().get("/admin/questions/stats");

        after.then().statusCode(200);
        assertEquals(questions(before, "SETUP") + 3, questions(after, "SETUP"));
        assertEquals(unanswered(before, "SETUP") + 2, unanswered(after, "SETUP"));
    }

    @Test
    void theListOfOpenQuestionsHoldsOnlyUnknownOnes() {
        String m = "m" + UUID.randomUUID().toString().replace("-", "");
        ask(Topic.BANK_ACCOUNTS, AnswerKind.UNKNOWN, "Offen " + m);
        ask(Topic.BANK_ACCOUNTS, AnswerKind.FAQ, "Beantwortet " + m);

        given().queryParam("kind", "UNKNOWN")
                .queryParam("topic", "BANK_ACCOUNTS")
                .queryParam("size", 100)
                .get("/admin/questions")
                .then()
                .statusCode(200)
                .body("items.summary", hasItem("Offen " + m))
                .body("items.summary", not(hasItem("Beantwortet " + m)))
                .body("items[0].kind", equalTo("UNKNOWN"));
    }

    @Test
    void aDayThatIsNoDayIsRefused() {
        given().queryParam("from", "gestern").get("/admin/questions/stats").then().statusCode(400);
        given().queryParam("to", "morgen").get("/admin/questions").then().statusCode(400);
    }

    @Test
    void theListIsPaged() {
        ask(Topic.OTHER, AnswerKind.UNKNOWN, "Eins");
        ask(Topic.OTHER, AnswerKind.UNKNOWN, "Zwei");

        given().queryParam("topic", "OTHER")
                .queryParam("size", 1)
                .get("/admin/questions")
                .then()
                .statusCode(200)
                .body("size", equalTo(1))
                .body("items.size()", equalTo(1));
        given().queryParam("size", 0).get("/admin/questions").then().statusCode(400);
        given().queryParam("page", -1).get("/admin/questions").then().statusCode(400);
    }
}
