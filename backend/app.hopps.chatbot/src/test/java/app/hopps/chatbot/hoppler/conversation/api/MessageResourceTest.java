package app.hopps.chatbot.hoppler.conversation.api;

import app.hopps.chatbot.hoppler.assistant.HopplerAssistant;
import app.hopps.chatbot.hoppler.assistant.IntentRouter;
import app.hopps.chatbot.hoppler.conversation.domain.AnswerKind;
import app.hopps.chatbot.hoppler.conversation.domain.Message;
import app.hopps.chatbot.hoppler.conversation.repository.MessageRepository;
import app.hopps.chatbot.hoppler.knowledge.KnowledgeCatalog;
import app.hopps.chatbot.hoppler.question.domain.QuestionLogEntry;
import app.hopps.chatbot.hoppler.question.repository.QuestionLogRepository;
import app.hopps.chatbot.hoppler.shared.domain.Topic;
import app.hopps.chatbot.hoppler.shared.domain.ConversationChannel;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.response.Response;
import io.smallrye.mutiny.Multi;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The message endpoint over HTTP with the router and the assistant replaced, the knowledge and the database real. */
@QuarkusTest
class MessageResourceTest {

    @InjectMock
    IntentRouter router;

    @InjectMock
    HopplerAssistant assistant;

    @Inject
    MessageRepository messages;

    @Inject
    KnowledgeCatalog catalog;

    @Inject
    QuestionLogRepository questionLog;

    private record Started(UUID id, String token) {
    }

    private Started start(ConversationChannel channel) {
        Response response = given().contentType("application/json")
                .body("{\"channel\":\"" + channel + "\",\"lang\":\"de\"}")
                .post("/chat/conversations");
        return new Started(UUID.fromString(response.path("id")), response.path("conversationToken"));
    }

    private io.restassured.specification.RequestSpecification post(Started conversation, String body) {
        return given().contentType("application/json")
                .accept("text/event-stream")
                .header("X-Hoppler-Conversation", conversation.token())
                .body(body);
    }

    private void routerAnswers(String json) {
        Mockito.when(router.route(Mockito.any(), Mockito.any(), Mockito.anyBoolean(), Mockito.any(), Mockito.any()))
                .thenReturn(json);
    }

    private void assistantStreams(String... chunks) {
        Mockito.when(assistant.explain(Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
                Mockito.anyBoolean())).thenReturn(Multi.createFrom().items(chunks));
    }

    @Test
    void faqAnswerIsSentVerbatimAndStored() {
        Started conversation = start(ConversationChannel.WEBSITE);
        routerAnswers("{\"kind\":\"FAQ\",\"faqId\":\"was-ist-ein-bommel\",\"topic\":\"BOMMEL\"}");
        String answer = catalog.faq("was-ist-ein-bommel", ConversationChannel.WEBSITE)
                .orElseThrow()
                .answerIn("de")
                .orElseThrow();

        String body = post(conversation, "{\"text\":\"Was ist ein Bommel?\"}").post(path(conversation))
                .then()
                .statusCode(200)
                .extract()
                .asString();

        assertTrue(body.contains(answer.lines().findFirst().orElseThrow()));
        assertTrue(body.contains("event:done"));
        assertTrue(body.contains("\"kind\":\"FAQ\""));
        assertTrue(body.contains("\"faqId\":\"was-ist-ein-bommel\""));
        var stored = messages.recent(conversation.id(), 10);
        assertEquals(2, stored.size());
        assertEquals("Was ist ein Bommel?", stored.get(0).getContent());
        assertEquals(answer, stored.get(1).getContent());
        assertEquals(AnswerKind.FAQ, stored.get(1).getKind());
        Mockito.verifyNoInteractions(assistant);
    }

    @Test
    void explanationIsStreamedWithoutTheMarkerAndStoredAsUnknown() {
        Started conversation = start(ConversationChannel.WEBSITE);
        routerAnswers("{\"kind\":\"EXPLAIN\",\"articleIds\":[],\"topic\":\"OTHER\"}");
        assistantStreams("Dazu habe ich ", "keine Information. ", "[[unk", "nown]]");

        String body = post(conversation, "{\"text\":\"Wie wird das Wetter?\"}").post(path(conversation))
                .then()
                .statusCode(200)
                .extract()
                .asString();

        assertFalse(body.contains("unknown"));
        assertTrue(body.contains("keine Information."));
        assertTrue(body.contains("\"kind\":\"UNKNOWN\""));
        Message answer = messages.recent(conversation.id(), 10).get(1);
        assertEquals("Dazu habe ich keine Information.", answer.getContent());
        assertEquals(AnswerKind.UNKNOWN, answer.getKind());
    }

    @Test
    void aClientThatDropsOneLeadingSpacePerLineGetsTheTextBack() {
        Started conversation = start(ConversationChannel.WEBSITE);
        routerAnswers("{\"kind\":\"EXPLAIN\",\"topic\":\"OTHER\"}");
        assistantStreams("Schritt 1\nSchritt 2", " und mehr", " noch mehr");

        String body = post(conversation, "{\"text\":\"Wie?\"}").post(path(conversation)).asString();

        assertEquals("Schritt 1\nSchritt 2 und mehr noch mehr", textOf(body));
        assertEquals("Schritt 1\nSchritt 2 und mehr noch mehr",
                messages.recent(conversation.id(), 10).get(1).getContent());
    }

    /** Reads the stream like a client: default events are text, one leading space of each data line is dropped. */
    private static String textOf(String stream) {
        StringBuilder text = new StringBuilder();
        for (String event : stream.split("\n\n")) {
            if (event.contains("event:done")) {
                continue;
            }
            text.append(event.lines()
                    .filter(line -> line.startsWith("data:"))
                    .map(line -> line.substring(5))
                    .map(value -> value.startsWith(" ") ? value.substring(1) : value)
                    .collect(java.util.stream.Collectors.joining("\n")));
        }
        return text.toString();
    }

    @Test
    void theQuestionIsLoggedWithoutPersonalData() {
        Started conversation = start(ConversationChannel.WEBSITE);
        routerAnswers(
                "{\"kind\":\"FAQ\",\"faqId\":\"was-ist-ein-bommel\",\"topic\":\"BOMMEL\",\"summary\":\"Protokollfrage von anna@example.org zu Bommeln\"}");

        post(conversation, "{\"text\":\"Was ist ein Bommel?\"}").post(path(conversation)).then().statusCode(200);

        var rows = questionLog.find("summary", "Protokollfrage von [entfernt] zu Bommeln").list();
        assertEquals(1, rows.size());
        QuestionLogEntry row = rows.get(0);
        assertEquals(ConversationChannel.WEBSITE, row.getChannel());
        assertEquals(Topic.BOMMEL, row.getTopic());
        assertEquals(AnswerKind.FAQ, row.getKind());
        assertEquals("was-ist-ein-bommel", row.getFaqId());
        assertFalse(row.isForwarded());
    }

    @Test
    void askingForALongerExplanationIsNotCountedAgain() {
        Started conversation = start(ConversationChannel.WEBSITE);
        routerAnswers("{\"kind\":\"EXPLAIN\",\"topic\":\"OTHER\",\"summary\":\"Wiederholte Frage ohne Eintrag\"}");
        assistantStreams("Eine Erklärung.");

        post(conversation, "{\"text\":\"Wie?\",\"explain\":true}").post(path(conversation)).then().statusCode(200);

        assertEquals(0, questionLog.find("summary", "Wiederholte Frage ohne Eintrag").count());
    }

    @Test
    void anotherConversationsTokenAndNoTokenAreNotFound() {
        Started mine = start(ConversationChannel.WEBSITE);
        Started other = start(ConversationChannel.WEBSITE);

        given().contentType("application/json")
                .header("X-Hoppler-Conversation", other.token())
                .body("{\"text\":\"Hallo\"}")
                .post(path(mine))
                .then()
                .statusCode(404);
        given().contentType("application/json").body("{\"text\":\"Hallo\"}").post(path(mine)).then().statusCode(404);
        given().contentType("application/json")
                .header("X-Hoppler-Conversation", mine.token())
                .body("{\"text\":\"Hallo\"}")
                .post("/chat/conversations/" + UUID.randomUUID() + "/messages")
                .then()
                .statusCode(404);
    }

    @Test
    void emptyTextAndReportModesAreRejected() {
        Started conversation = start(ConversationChannel.WEBSITE);

        post(conversation, "{\"text\":\"  \"}").post(path(conversation)).then().statusCode(400);
        post(conversation, "{\"text\":\"Ein Fehler\",\"mode\":\"BUG\"}").post(path(conversation))
                .then()
                .statusCode(400);
        post(conversation, "{\"text\":\"Hallo\",\"mode\":\"FEATURE\",\"explain\":true}").post(path(conversation))
                .then()
                .statusCode(400);
    }

    @Test
    void aBrokenModelAnswersWith503AndACode() {
        Started conversation = start(ConversationChannel.WEBSITE);
        Mockito.when(router.route(Mockito.any(), Mockito.any(), Mockito.anyBoolean(), Mockito.any(), Mockito.any()))
                .thenThrow(new RuntimeException("connection refused"));

        post(conversation, "{\"text\":\"Hallo\"}").post(path(conversation))
                .then()
                .statusCode(503)
                .body("code", equalTo("HOPPLER_LLM_UNAVAILABLE"));
        assertEquals(0, messages.recent(conversation.id(), 10).size());
    }

    @Test
    void preflightAllowsTheWidgetOriginAndTheConversationHeader() {
        given().header("Origin", "http://localhost:5174")
                .header("Access-Control-Request-Method", "POST")
                .header("Access-Control-Request-Headers", "x-hoppler-conversation,content-type")
                .options("/chat/conversations/" + UUID.randomUUID() + "/messages")
                .then()
                .statusCode(200)
                .header("Access-Control-Allow-Origin", "http://localhost:5174")
                .header("Access-Control-Allow-Headers", containsString("x-hoppler-conversation"));
    }

    private static String path(Started conversation) {
        return "/chat/conversations/" + conversation.id() + "/messages";
    }
}
