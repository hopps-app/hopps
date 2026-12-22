package app.hopps.chatbot.hoppler.conversation.service;

import app.hopps.chatbot.hoppler.assistant.ContextAssembler;
import app.hopps.chatbot.hoppler.assistant.HopplerAssistant;
import app.hopps.chatbot.hoppler.assistant.IntentRouter;
import app.hopps.chatbot.hoppler.assistant.RoutingService;
import app.hopps.chatbot.hoppler.conversation.domain.AnswerKind;
import app.hopps.chatbot.hoppler.conversation.domain.Conversation;
import app.hopps.chatbot.hoppler.conversation.repository.MessageRepository;
import app.hopps.chatbot.hoppler.knowledge.Article;
import app.hopps.chatbot.hoppler.knowledge.FaqEntry;
import app.hopps.chatbot.hoppler.knowledge.Knowledge;
import app.hopps.chatbot.hoppler.knowledge.KnowledgeCatalog;
import app.hopps.chatbot.hoppler.question.service.QuestionLogService;
import app.hopps.chatbot.hoppler.shared.budget.CallUsage;
import app.hopps.chatbot.hoppler.shared.budget.TokenBudget;
import app.hopps.chatbot.hoppler.shared.domain.ConversationChannel;
import app.hopps.chatbot.hoppler.shared.domain.MessageMode;
import app.hopps.chatbot.hoppler.shared.domain.Topic;
import app.hopps.chatbot.hoppler.shared.ratelimit.HopplerLimits;
import app.hopps.chatbot.hoppler.shared.security.CallerIdentity;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.quarkus.test.junit.QuarkusTest;
import io.smallrye.mutiny.Multi;
import jakarta.inject.Inject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The chat flow with a router and an assistant that answer with prepared texts, against a small knowledge of its own
 * and the real database.
 */
@QuarkusTest
class HopplerChatServiceTest {

    @Inject
    MessageRepository messages;

    @Inject
    ConversationService conversations;

    @Inject
    HopplerLimits limits;

    @Inject
    TokenBudget budget;

    @Inject
    CallUsage usage;

    @Inject
    QuestionLogService questionLog;

    @Inject
    ObjectMapper mapper;

    private final IntentRouter router = Mockito.mock(IntentRouter.class);
    private final HopplerAssistant assistant = Mockito.mock(HopplerAssistant.class);
    private HopplerChatService service;

    @BeforeEach
    void setUp() {
        KnowledgeCatalog catalog = KnowledgeCatalog.of(new Knowledge(
                List.of(new FaqEntry("f-beleg", Topic.RECEIPTS, "Wie lade ich einen Beleg hoch?", List.of(),
                        Map.of("de", "Unter Belege."), Set.of())),
                List.of(article("a-belege", Topic.RECEIPTS), article("a-bommel", Topic.BOMMEL),
                        article("a-mitglieder", Topic.MEMBERS))));
        service = new HopplerChatService(messages, limits, budget, usage, new RoutingService(router, catalog, mapper),
                new ContextAssembler(catalog, new SimpleMeterRegistry()), assistant, catalog, questionLog);
        Mockito.when(assistant.explain(Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
                Mockito.anyBoolean())).thenReturn(Multi.createFrom().items("Eine Erklärung."));
    }

    private static Article article(String id, Topic topic) {
        return new Article(id, "Titel " + id, "Kurz", topic, LocalDate.of(2026, 12, 1), "Text von " + id);
    }

    private Conversation start(String lang) {
        return conversations.start(ConversationChannel.APP, lang, CallerIdentity.anonymous(), Optional.empty());
    }

    private void routerAnswers(String json) {
        Mockito.when(router.route(Mockito.any(), Mockito.any(), Mockito.anyBoolean(), Mockito.any(), Mockito.any()))
                .thenReturn(json);
    }

    private List<ChatEvent> ask(Conversation conversation, String text, boolean explain) {
        return service.answer(conversation, CallerIdentity.anonymous(), "10.0.0.1", text, MessageMode.ASK, explain)
                .collect()
                .asList()
                .await()
                .indefinitely();
    }

    private String lastMaterial() {
        var material = ArgumentCaptor.forClass(String.class);
        Mockito.verify(assistant, Mockito.atLeastOnce())
                .explain(Mockito.any(), material.capture(), Mockito.any(), Mockito.any(), Mockito.any(),
                        Mockito.anyBoolean());
        return material.getValue();
    }

    @Test
    void theAssistantGetsOnlyTheSelectedArticles() {
        routerAnswers("{\"kind\":\"EXPLAIN\",\"articleIds\":[\"a-bommel\"],\"topic\":\"BOMMEL\",\"summary\":\"s\"}");

        List<ChatEvent> events = ask(start("de"), "Was ist ein Bommel genau?", false);

        assertTrue(lastMaterial().contains("Text von a-bommel"));
        assertFalse(lastMaterial().contains("Text von a-belege"));
        assertFalse(lastMaterial().contains("Text von a-mitglieder"));
        assertEquals(new ChatEvent.Done(AnswerKind.EXPLAIN, null), events.get(events.size() - 1));
    }

    @Test
    void aFollowUpKeepsTheArticlesOfTheAnswerBefore() {
        Conversation conversation = start("de");
        routerAnswers("{\"kind\":\"EXPLAIN\",\"articleIds\":[\"a-bommel\"],\"topic\":\"BOMMEL\"}");
        ask(conversation, "Was ist ein Bommel?", false);

        routerAnswers("{\"kind\":\"EXPLAIN\",\"articleIds\":[\"a-mitglieder\"],\"topic\":\"MEMBERS\"}");
        ask(conversation, "Und wer darf dort etwas sehen?", false);

        assertTrue(lastMaterial().contains("Text von a-mitglieder"));
        assertTrue(lastMaterial().contains("Text von a-bommel"));
        assertEquals(List.of("a-mitglieder", "a-bommel"), messages.latestArticleIds(conversation.getId()));
    }

    @Test
    void theExplainFlagSendsAnExplanationEvenWhenTheRouterFindsTheFaq() {
        routerAnswers("{\"kind\":\"FAQ\",\"faqId\":\"f-beleg\",\"topic\":\"RECEIPTS\"}");

        List<ChatEvent> events = ask(start("de"), "Wie lade ich einen Beleg hoch?", true);

        Mockito.verify(assistant)
                .explain(Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
                        Mockito.anyBoolean());
        assertEquals(new ChatEvent.Done(AnswerKind.EXPLAIN, null), events.get(events.size() - 1));
        // The FAQ entry of the topic is part of the material, so the assistant knows what was said before
        assertTrue(lastMaterial().contains("Unter Belege."));
    }

    @Test
    void aFaqWithoutTheLanguageOfThePersonIsExplained() {
        routerAnswers("{\"kind\":\"FAQ\",\"faqId\":\"f-beleg\",\"topic\":\"RECEIPTS\"}");

        List<ChatEvent> events = ask(start("uk"), "Як завантажити чек?", false);

        assertEquals(new ChatEvent.Done(AnswerKind.EXPLAIN, null), events.get(events.size() - 1));
        assertTrue(lastMaterial().contains("Unter Belege."));
    }

    @Test
    void aFaqAnswerSkipsTheAssistant() {
        routerAnswers("{\"kind\":\"FAQ\",\"faqId\":\"f-beleg\",\"topic\":\"RECEIPTS\"}");

        List<ChatEvent> events = ask(start("de"), "Wie lade ich einen Beleg hoch?", false);

        assertEquals(List.of(new ChatEvent.Text("Unter Belege."), new ChatEvent.Done(AnswerKind.FAQ, "f-beleg")),
                events);
        Mockito.verifyNoInteractions(assistant);
    }

    @Test
    void theAssistantReadsOnlyTheMessagesOfItsOwnConversation() {
        Conversation mine = start("de");
        Conversation other = start("de");
        routerAnswers("{\"kind\":\"EXPLAIN\",\"topic\":\"OTHER\"}");
        ask(other, "Geheime Frage der anderen", false);

        ask(mine, "Erste Frage", false);
        ask(mine, "Zweite Frage", false);

        var recent = ArgumentCaptor.forClass(String.class);
        Mockito.verify(assistant, Mockito.times(3))
                .explain(Mockito.any(), Mockito.any(), recent.capture(), Mockito.any(), Mockito.any(),
                        Mockito.anyBoolean());
        String lastHistory = recent.getAllValues().get(2);
        assertTrue(lastHistory.contains("Person: Erste Frage"));
        assertTrue(lastHistory.contains("Hoppler: Eine Erklärung."));
        assertFalse(lastHistory.contains("Geheime"));
    }
}
