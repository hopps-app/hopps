package app.hopps.chatbot.hoppler.report.api;

import app.hopps.chatbot.hoppler.assistant.HopplerAssistant;
import app.hopps.chatbot.hoppler.assistant.IntentRouter;
import app.hopps.chatbot.hoppler.question.repository.QuestionLogRepository;
import app.hopps.chatbot.hoppler.report.repository.ReportRepository;
import app.hopps.chatbot.hoppler.report.service.ReportWriter;
import app.hopps.chatbot.hoppler.shared.domain.ReportType;
import app.hopps.chatbot.hoppler.shared.domain.Topic;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.response.Response;
import io.smallrye.mutiny.Multi;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** Forwarding the open question over HTTP: the real database, the model replaced. */
@QuarkusTest
class ForwardResourceTest {

    @InjectMock
    IntentRouter router;

    @InjectMock
    HopplerAssistant assistant;

    @InjectMock
    ReportWriter writer;

    @Inject
    ReportRepository reports;

    @Inject
    QuestionLogRepository questionLog;

    private record Started(UUID id, String token) {
    }

    private Started start() {
        Response response = given().contentType("application/json")
                .body("{\"channel\":\"WEBSITE\",\"lang\":\"de\"}")
                .post("/chat/conversations");
        return new Started(UUID.fromString(response.path("id")), response.path("conversationToken"));
    }

    /** The person asks, and Hoppler does not know. */
    private Started unknownQuestion(String question) {
        Started conversation = start();
        Mockito.when(router.route(Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any()))
                .thenReturn("{\"kind\":\"EXPLAIN\",\"articleIds\":[],\"topic\":\"OTHER\"}");
        Mockito.when(assistant.explain(Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
                Mockito.anyBoolean()))
                .thenReturn(Multi.createFrom().items("Dazu habe ich keine Information. [[unknown]]"));
        given().contentType("application/json")
                .accept("text/event-stream")
                .header("X-Hoppler-Conversation", conversation.token())
                .body("{\"text\":\"" + question + "\"}")
                .post("/chat/conversations/" + conversation.id() + "/messages")
                .then()
                .statusCode(200);
        return conversation;
    }

    private Response forward(Started conversation) {
        return given().header("X-Hoppler-Conversation", conversation.token())
                .post("/chat/conversations/" + conversation.id() + "/forward");
    }

    @Test
    @Transactional
    void theQuestionIsStoredAsTyped_withItsRewordingAsTheTitle() {
        Started conversation = unknownQuestion("ist hopps umsonst??");
        Mockito.when(writer.write(Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any()))
                .thenReturn(
                        "{\"topic\":\"OTHER\",\"title\":\"Ist hopps kostenlos?\",\"description\":\"Frage nach den Kosten.\"}");
        long forwardedBefore = questionLog.count("forwarded", true);

        Response response = forward(conversation);

        response.then().statusCode(201);
        var report = reports.findById(UUID.fromString(response.path("id")));
        assertEquals(ReportType.QUESTION, report.getType());
        assertEquals("Ist hopps kostenlos?", report.getTitle());
        assertEquals("ist hopps umsonst??", report.getDescription());
        assertEquals(conversation.id(), report.getConversationId());
        assertEquals(forwardedBefore + 1, questionLog.count("forwarded", true));
    }

    @Test
    @Transactional
    void withoutAUsableRewordingTheTypedQuestionIsTheTitle() {
        Started conversation = unknownQuestion("Wie wird das Wetter?");
        Mockito.when(writer.write(Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any()))
                .thenReturn("kein json");

        Response response = forward(conversation);

        response.then().statusCode(201);
        var report = reports.findById(UUID.fromString(response.path("id")));
        assertEquals("Wie wird das Wetter?", report.getTitle());
        assertEquals("Wie wird das Wetter?", report.getDescription());
        assertEquals(Topic.OTHER, report.getTopic());
    }

    @Test
    void aQuestionIsForwardedOnce() {
        Started conversation = unknownQuestion("Gibt es eine Schnittstelle zu DATEV?");
        Mockito.when(writer.write(Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any()))
                .thenReturn(
                        "{\"topic\":\"REPORTS\",\"title\":\"Gibt es eine DATEV-Schnittstelle?\",\"description\":\"x\"}");
        long reportsBefore = reports.count();

        forward(conversation).then().statusCode(201);
        forward(conversation).then().statusCode(409).body("code", equalTo("ALREADY_FORWARDED"));

        assertEquals(reportsBefore + 1, reports.count());
    }

    @Test
    void anAnswerThatIsNotUnknownCannotBeForwarded() {
        forward(start()).then().statusCode(409).body("code", equalTo("NOTHING_TO_FORWARD"));
    }

    @Test
    void aStrangersConversationIsNotFound() {
        Started conversation = start();

        given().header("X-Hoppler-Conversation", "anderer-token")
                .post("/chat/conversations/" + conversation.id() + "/forward")
                .then()
                .statusCode(404);
        given().post("/chat/conversations/" + UUID.randomUUID() + "/forward").then().statusCode(404);
    }
}
