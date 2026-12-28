package app.hopps.chatbot.hoppler.assistant;

import app.hopps.chatbot.hoppler.knowledge.KnowledgeCatalog;
import app.hopps.chatbot.hoppler.knowledge.KnowledgeIndex;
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

    /** The label the router list gives an entry of the APP channel. */
    private String label(String faqId) {
        return catalog.index(ConversationChannel.APP).labelOf(faqId).orElseThrow();
    }

    private RoutingService service(String... answers) {
        Deque<String> queue = new ArrayDeque<>(List.of(answers));
        IntentRouter fake = (question, recent, faqIndex, articleIndex) -> {
            prompts.add(faqIndex);
            return queue.removeFirst();
        };
        // The prepared answers name entries that are no close match of the question, so the router reads the full lists
        var fullLists = new KnowledgeShortlist(null, null, catalog, null) {
            @Override
            public KnowledgeIndex index(ConversationChannel channel, String question) {
                return catalog.index(channel);
            }
        };
        return new RoutingService(fake, catalog, fullLists, mapper);
    }

    private Route route(RoutingService service, MessageMode mode) {
        return service.route(ConversationChannel.APP, mode, "Wie lade ich einen Beleg hoch?", "");
    }

    @Test
    void faqMatchIsKept() {
        Route route = route(
                service("""
                        {"kind":"FAQ","faqId":"%s","articleIds":[],"topic":"RECEIPTS","summary":"Beleg hochladen"}
                        """.formatted(label("was-ist-ein-bommel"))),
                MessageMode.ASK);

        assertEquals(Route.Kind.FAQ, route.kind());
        assertEquals("was-ist-ein-bommel", route.faqId());
        assertEquals(Topic.RECEIPTS, route.topic());
    }

    @Test
    void jsonInsideACodeBlockIsRead() {
        Route route = route(service("""
                Hier:
                ```json
                {"kind":"faq","faqId":"%s","articleIds":null,"topic":"receipts","summary":"x"}
                ```
                """.formatted(label("was-ist-ein-bommel"))), MessageMode.ASK);

        assertEquals(Route.Kind.FAQ, route.kind());
        assertEquals(Topic.RECEIPTS, route.topic());
    }

    @Test
    void unknownFaqIdBecomesExplain() {
        Route route = route(service("""
                {"kind":"FAQ","faqId":"FAQ999","articleIds":[],"topic":"OTHER","summary":""}
                """), MessageMode.ASK);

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

        String listed = catalog.faq("was-ist-ein-bommel", ConversationChannel.APP).orElseThrow().question();
        String websiteOnly = catalog.faq("verein-registrieren", ConversationChannel.WEBSITE).orElseThrow().question();
        assertTrue(prompts.get(0).contains(listed));
        assertFalse(prompts.get(0).contains(websiteOnly));
        // The model sees labels, not ids
        assertFalse(prompts.get(0).contains("was-ist-ein-bommel"));
    }
}
