package app.hopps.chatbot.hoppler.assistant;

import app.hopps.chatbot.hoppler.knowledge.Article;
import app.hopps.chatbot.hoppler.knowledge.FaqEntry;
import app.hopps.chatbot.hoppler.knowledge.Knowledge;
import app.hopps.chatbot.hoppler.knowledge.KnowledgeCatalog;
import app.hopps.chatbot.hoppler.shared.domain.ConversationChannel;
import app.hopps.chatbot.hoppler.shared.domain.Topic;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ContextAssemblerTest {

    private static final ConversationChannel APP = ConversationChannel.APP;

    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();

    private static Article article(String id) {
        return article(id, Topic.RECEIPTS);
    }

    private static Article article(String id, Topic topic) {
        return new Article(id, "Titel " + id, "Kurz", topic, LocalDate.of(2026, 12, 1), "Text " + id);
    }

    private static FaqEntry faq(String id, Topic topic, Map<String, String> answer, Set<ConversationChannel> channels) {
        return new FaqEntry(id, topic, "Frage " + id, List.of(), answer, channels);
    }

    private ContextAssembler assembler(int articles) {
        List<Article> list = IntStream.rangeClosed(1, articles).mapToObj(i -> article("a" + i)).toList();
        List<FaqEntry> faq = List.of(
                faq("f-receipts", Topic.RECEIPTS, Map.of("de", "Antwort de", "en", "Answer en"), Set.of()),
                faq("f-bommel", Topic.BOMMEL, Map.of("de", "Bommel de"), Set.of()),
                faq("f-web", Topic.RECEIPTS, Map.of("de", "Nur Website"), Set.of(ConversationChannel.WEBSITE)));
        return new ContextAssembler(KnowledgeCatalog.of(new Knowledge(faq, list)), registry);
    }

    private static Route route(String faqId, Topic topic, String... articleIds) {
        return new Route(faqId == null ? Route.Kind.EXPLAIN : Route.Kind.FAQ, faqId, List.of(articleIds), topic, "");
    }

    private double fallbacks(String scope) {
        var counter = registry.find("hoppler_router_fallback_total").tag("scope", scope).counter();
        return counter == null ? 0 : counter.count();
    }

    @Test
    void anArticleOfAnotherChannelIsNeverLoaded() {
        Article appOnly = new Article("a-app", "Titel", "Kurz", Topic.RECEIPTS, LocalDate.of(2026, 12, 1), "Text a-app",
                Set.of(APP));
        var assembler = new ContextAssembler(KnowledgeCatalog.of(new Knowledge(List.of(), List.of(appOnly))), registry);

        AssistantContext chosen = assembler.assemble(ConversationChannel.WEBSITE, route(null, Topic.RECEIPTS, "a-app"),
                List.of("a-app"), "de");
        AssistantContext inApp = assembler.assemble(APP, route(null, Topic.RECEIPTS, "a-app"), List.of(), "de");

        assertFalse(chosen.material().contains("Text a-app"));
        assertTrue(chosen.articleIds().isEmpty());
        assertEquals(List.of("a-app"), inApp.articleIds());
    }

    @Test
    void loadsTheSelectedArticlesAndTheFaqOfTheTopic() {
        AssistantContext context = assembler(6).assemble(APP, route(null, Topic.RECEIPTS, "a2"), List.of(), "de");

        assertEquals(List.of("a2"), context.articleIds());
        assertTrue(context.material().contains("Text a2"));
        assertFalse(context.material().contains("Text a1"));
        assertTrue(context.material().contains("Antwort de"));
        assertFalse(context.material().contains("Bommel de"));
        assertFalse(context.fallback());
        assertEquals(0, fallbacks("topic") + fallbacks("all"));
    }

    @Test
    void faqOfTheOtherChannelIsNotInTheMaterial() {
        AssistantContext context = assembler(2).assemble(APP, route(null, Topic.RECEIPTS, "a1"), List.of(), "de");

        assertFalse(context.material().contains("Nur Website"));
    }

    @Test
    void unknownArticleIdsAreDropped() {
        AssistantContext context = assembler(2).assemble(APP, route(null, Topic.OTHER, "x", "a1"), List.of("y"), "de");

        assertEquals(List.of("a1"), context.articleIds());
    }

    @Test
    void articlesOfThePreviousAnswerComeAfterTheSelectedOnes() {
        AssistantContext context = assembler(6).assemble(APP, route(null, Topic.OTHER, "a3"), List.of("a1", "a3"),
                "de");

        assertEquals(List.of("a3", "a1"), context.articleIds());
    }

    @Test
    void thereAreAtMostFiveArticles() {
        AssistantContext context = assembler(8).assemble(APP, route(null, Topic.OTHER, "a1", "a2", "a3"),
                List.of("a4", "a5", "a6"), "de");

        assertEquals(List.of("a1", "a2", "a3", "a4", "a5"), context.articleIds());
    }

    private ContextAssembler assemblerWithTopics() {
        List<Article> list = List.of(article("r1", Topic.RECEIPTS), article("r2", Topic.RECEIPTS),
                article("b1", Topic.BOMMEL));
        return new ContextAssembler(KnowledgeCatalog.of(new Knowledge(List.of(), list)), registry);
    }

    @Test
    void noArticleAtAllLoadsTheArticlesOfTheTopic() {
        AssistantContext context = assemblerWithTopics().assemble(APP, route(null, Topic.RECEIPTS), List.of(), "de");

        assertEquals(List.of("r1", "r2"), context.articleIds());
        assertTrue(context.fallback());
        assertEquals(1, fallbacks("topic"));
        assertEquals(0, fallbacks("all"));
    }

    @Test
    void aTopicWithoutArticlesLoadsEveryArticle() {
        AssistantContext context = assemblerWithTopics().assemble(APP, route(null, Topic.MEMBERS), List.of(), "de");

        assertEquals(List.of("r1", "r2", "b1"), context.articleIds());
        assertEquals(1, fallbacks("all"));
    }

    @Test
    void topicOtherLoadsEveryArticle() {
        AssistantContext context = assemblerWithTopics().assemble(APP, route(null, Topic.OTHER), List.of(), "de");

        assertEquals(List.of("r1", "r2", "b1"), context.articleIds());
        assertEquals(1, fallbacks("all"));
    }

    @Test
    void aPreviousArticleIsNoFallback() {
        AssistantContext context = assembler(3).assemble(APP, route(null, Topic.OTHER), List.of("a2"), "de");

        assertEquals(List.of("a2"), context.articleIds());
        assertFalse(context.fallback());
    }

    @Test
    void theMatchedFaqEntryIsIncludedEvenOutsideItsTopic() {
        AssistantContext context = assembler(2).assemble(APP, route("f-bommel", Topic.RECEIPTS, "a1"), List.of(), "de");

        assertTrue(context.material().contains("Bommel de"));
        assertTrue(context.material().contains("Antwort de"));
    }

    @Test
    void faqAnswerIsInThePersonsLanguageOrGerman() {
        ContextAssembler assembler = assembler(1);

        assertTrue(assembler.assemble(APP, route(null, Topic.RECEIPTS, "a1"), List.of(), "en")
                .material()
                .contains("Answer en"));
        assertTrue(assembler.assemble(APP, route("f-bommel", Topic.OTHER, "a1"), List.of(), "en")
                .material()
                .contains("Bommel de"));
    }
}
