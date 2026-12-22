package app.hopps.chatbot.hoppler.assistant;

import app.hopps.chatbot.hoppler.knowledge.KnowledgeCatalog;
import app.hopps.chatbot.hoppler.shared.domain.ConversationChannel;
import app.hopps.chatbot.hoppler.shared.domain.MessageMode;
import app.hopps.chatbot.hoppler.shared.domain.Topic;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Runs the real knowledge files against a router that answers with prepared texts. */
@QuarkusTest
class RoutingServiceTest {

    @Inject
    KnowledgeCatalog catalog;

    @Inject
    ObjectMapper mapper;

    private final List<String> prompts = new ArrayList<>();

    private RoutingService service(String... answers) {
        Deque<String> queue = new ArrayDeque<>(List.of(answers));
        IntentRouter fake = (question, recent, explain, faqIndex, articleIndex) -> {
            prompts.add(faqIndex);
            return queue.removeFirst();
        };
        return new RoutingService(fake, catalog, mapper);
    }

    private Route route(RoutingService service, MessageMode mode) {
        return route(service, mode, false);
    }

    private Route route(RoutingService service, MessageMode mode, boolean explain) {
        return service.route(ConversationChannel.APP, mode, explain, "Wie lade ich einen Beleg hoch?", "");
    }

    @Test
    void faqMatchIsKept() {
        Route route = route(service("""
                {"kind":"FAQ","faqId":"beleg-hochladen","articleIds":[],"topic":"RECEIPTS","summary":"Beleg hochladen"}
                """), MessageMode.ASK);

        assertEquals(Route.Kind.FAQ, route.kind());
        assertEquals("beleg-hochladen", route.faqId());
        assertEquals(Topic.RECEIPTS, route.topic());
    }

    @Test
    void jsonInsideACodeBlockIsRead() {
        Route route = route(service("""
                Hier:
                ```json
                {"kind":"faq","faqId":"beleg-hochladen","articleIds":null,"topic":"receipts","summary":"x"}
                ```
                """), MessageMode.ASK);

        assertEquals(Route.Kind.FAQ, route.kind());
        assertEquals(Topic.RECEIPTS, route.topic());
    }

    @Test
    void unknownFaqIdBecomesExplain() {
        Route route = route(service("""
                {"kind":"FAQ","faqId":"gibt-es-nicht","articleIds":[],"topic":"OTHER","summary":""}
                """), MessageMode.ASK);

        assertEquals(Route.Kind.EXPLAIN, route.kind());
        assertNull(route.faqId());
    }

    @Test
    void faqOfTheOtherChannelBecomesExplain() {
        Route route = route(service("""
                {"kind":"FAQ","faqId":"verein-registrieren","articleIds":[],"topic":"SETUP","summary":""}
                """), MessageMode.ASK);

        assertEquals(Route.Kind.EXPLAIN, route.kind());
    }

    @Test
    void explainRequestNeverSendsTheFaqAnswer() {
        Route route = route(service("""
                {"kind":"FAQ","faqId":"beleg-hochladen","articleIds":[],"topic":"RECEIPTS","summary":""}
                """), MessageMode.ASK, true);

        assertEquals(Route.Kind.EXPLAIN, route.kind());
        assertNull(route.faqId());
    }

    @Test
    void unknownArticlesAreDropped() {
        Route route = route(service("""
                {"kind":"EXPLAIN","faqId":null,"articleIds":["gibt-es-nicht","auch-nicht"],"topic":"OTHER","summary":""}
                """), MessageMode.ASK);

        assertTrue(route.articleIds().isEmpty());
    }

    @Test
    void unknownTopicBecomesOther() {
        Route route = route(service("""
                {"kind":"EXPLAIN","faqId":null,"articleIds":[],"topic":"WEATHER","summary":"s"}
                """), MessageMode.ASK);

        assertEquals(Topic.OTHER, route.topic());
    }

    @Test
    void longSummaryIsCut() {
        Route route = route(
                service("{\"kind\":\"EXPLAIN\",\"topic\":\"OTHER\",\"summary\":\"" + "a".repeat(500) + "\"}"),
                MessageMode.ASK);

        assertEquals(RouteParser.MAX_SUMMARY_CHARS, route.summary().length());
    }

    @Test
    void invalidAnswerIsRetriedOnce() {
        RoutingService service = service("das ist kein json", """
                {"kind":"EXPLAIN","faqId":null,"articleIds":[],"topic":"BOMMEL","summary":"s"}
                """);

        Route route = route(service, MessageMode.ASK);

        assertEquals(Topic.BOMMEL, route.topic());
        assertEquals(2, prompts.size());
    }

    @Test
    void twoInvalidAnswersFallBackToExplain() {
        Route route = route(service("nope", "{\"kind\":\"MAYBE\"}"), MessageMode.ASK);

        assertEquals(Route.fallback(), route);
    }

    @Test
    void routerSeesOnlyTheFaqOfTheChannel() {
        route(service("{\"kind\":\"EXPLAIN\",\"topic\":\"OTHER\"}"), MessageMode.ASK);

        assertTrue(prompts.get(0).contains("beleg-hochladen"));
        assertFalse(prompts.get(0).contains("verein-registrieren"));
    }
}
