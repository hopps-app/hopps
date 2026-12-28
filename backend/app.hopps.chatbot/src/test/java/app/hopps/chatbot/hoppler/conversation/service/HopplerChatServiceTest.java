package app.hopps.chatbot.hoppler.conversation.service;

import app.hopps.chatbot.hoppler.assistant.ContextAssembler;
import app.hopps.chatbot.hoppler.assistant.HopplerAssistant;
import app.hopps.chatbot.hoppler.assistant.IntentRouter;
import app.hopps.chatbot.hoppler.assistant.KnowledgeShortlist;
import app.hopps.chatbot.hoppler.assistant.RoutingService;
import app.hopps.chatbot.hoppler.conversation.domain.AnswerKind;
import app.hopps.chatbot.hoppler.report.FakeReportWriter;
import app.hopps.chatbot.hoppler.shared.domain.ReportType;
import app.hopps.chatbot.hoppler.report.kind.BugKind;
import app.hopps.chatbot.hoppler.report.kind.ReportKinds;
import app.hopps.chatbot.hoppler.report.service.AttachmentService;
import app.hopps.chatbot.hoppler.report.service.ReportAssistant;
import app.hopps.chatbot.hoppler.report.service.ReportDrafter;
import app.hopps.chatbot.hoppler.report.service.ReportService;
import app.hopps.chatbot.hoppler.conversation.domain.Conversation;
import app.hopps.chatbot.hoppler.conversation.repository.MessageRepository;
import app.hopps.chatbot.hoppler.knowledge.Article;
import app.hopps.chatbot.hoppler.knowledge.FaqEntry;
import app.hopps.chatbot.hoppler.knowledge.KnowledgeIndex;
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
import app.hopps.chatbot.org.service.OrgReportGateway;
import io.quarkus.test.InjectMock;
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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import app.hopps.chatbot.hoppler.shared.budget.LlmUnavailableException;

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

    @Inject
    ReportService reportService;

    @Inject
    AttachmentService attachments;

    @InjectMock
    OrgReportGateway orgReports;

    private final IntentRouter router = Mockito.mock(IntentRouter.class);
    private final HopplerAssistant assistant = Mockito.mock(HopplerAssistant.class);
    private final ReportAssistant reportAssistant = Mockito.mock(ReportAssistant.class);
    private final FakeReportWriter writer = new FakeReportWriter();
    private HopplerChatService service;

    @BeforeEach
    void setUp() {
        KnowledgeCatalog catalog = KnowledgeCatalog.of(new Knowledge(
                List.of(new FaqEntry("f-beleg", Topic.RECEIPTS, "Wie lade ich einen Beleg hoch?", List.of(),
                        Map.of("de", "Unter Belege."), Set.of())),
                List.of(article("a-belege", Topic.RECEIPTS), article("a-bommel", Topic.BOMMEL),
                        article("a-mitglieder", Topic.MEMBERS))));
        service = new HopplerChatService(messages, limits, budget, usage, new RoutingService(router, catalog,
                new KnowledgeShortlist(null, null, catalog, null) {
                    @Override
                    public KnowledgeIndex index(ConversationChannel channel, String question) {
                        return catalog.index(channel);
                    }
                }, mapper),
                new ContextAssembler(catalog, new SimpleMeterRegistry()), assistant, catalog, questionLog,
                new ReportKinds(List.of(new BugKind(new ReportDrafter(writer, mapper), reportService))),
                reportAssistant, attachments);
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
        Mockito.when(router.route(Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any()))
                .thenReturn(json);
    }

    private List<ChatEvent> ask(Conversation conversation, String text) {
        return service.answer(conversation, CallerIdentity.anonymous(), "10.0.0.1", text, MessageMode.ASK)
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

        List<ChatEvent> events = ask(start("de"), "Was ist ein Bommel genau?");

        assertTrue(lastMaterial().contains("Text von a-bommel"));
        assertFalse(lastMaterial().contains("Text von a-belege"));
        assertFalse(lastMaterial().contains("Text von a-mitglieder"));
        assertEquals(new ChatEvent.Done(AnswerKind.EXPLAIN, null), events.get(events.size() - 1));
    }

    @Test
    void aFollowUpKeepsTheArticlesOfTheAnswerBefore() {
        Conversation conversation = start("de");
        routerAnswers("{\"kind\":\"EXPLAIN\",\"articleIds\":[\"a-bommel\"],\"topic\":\"BOMMEL\"}");
        ask(conversation, "Was ist ein Bommel?");

        routerAnswers("{\"kind\":\"EXPLAIN\",\"articleIds\":[\"a-mitglieder\"],\"topic\":\"MEMBERS\"}");
        ask(conversation, "Und wer darf dort etwas sehen?");

        assertTrue(lastMaterial().contains("Text von a-mitglieder"));
        assertTrue(lastMaterial().contains("Text von a-bommel"));
        assertEquals(List.of("a-mitglieder", "a-bommel"), messages.latestArticleIds(conversation.getId()));
    }

    @Test
    void aFaqWithoutTheLanguageOfThePersonIsExplained() {
        routerAnswers("{\"kind\":\"FAQ\",\"faqId\":\"FAQ01\",\"topic\":\"RECEIPTS\"}");

        List<ChatEvent> events = ask(start("uk"), "Як завантажити чек?");

        assertEquals(new ChatEvent.Done(AnswerKind.EXPLAIN, null), events.get(events.size() - 1));
        assertTrue(lastMaterial().contains("Unter Belege."));
    }

    @Test
    void aFaqAnswerSkipsTheAssistant() {
        routerAnswers("{\"kind\":\"FAQ\",\"faqId\":\"FAQ01\",\"topic\":\"RECEIPTS\"}");

        List<ChatEvent> events = ask(start("de"), "Wie lade ich einen Beleg hoch?");

        assertEquals(List.of(new ChatEvent.Text("Unter Belege."), new ChatEvent.Done(AnswerKind.FAQ, "f-beleg")),
                events);
        Mockito.verifyNoInteractions(assistant);
    }

    @Test
    void theAssistantReadsOnlyTheMessagesOfItsOwnConversation() {
        Conversation mine = start("de");
        Conversation other = start("de");
        routerAnswers("{\"kind\":\"EXPLAIN\",\"topic\":\"OTHER\"}");
        ask(other, "Geheime Frage der anderen");

        ask(mine, "Erste Frage");
        ask(mine, "Zweite Frage");

        var recent = ArgumentCaptor.forClass(String.class);
        Mockito.verify(assistant, Mockito.times(3))
                .explain(Mockito.any(), Mockito.any(), recent.capture(), Mockito.any(), Mockito.any(),
                        Mockito.anyBoolean());
        String lastHistory = recent.getAllValues().get(2);
        assertTrue(lastHistory.contains("Person: Erste Frage"));
        assertTrue(lastHistory.contains("Hoppler: Eine Erklärung."));
        assertFalse(lastHistory.contains("Geheime"));
    }

    private List<ChatEvent> report(Conversation conversation, String text) {
        return service.answer(conversation, CallerIdentity.anonymous(), "10.0.0.1", text, MessageMode.BUG)
                .collect()
                .asList()
                .await()
                .indefinitely();
    }

    private void reportAssistantSays(String... chunks) {
        Mockito.when(reportAssistant.ask(Mockito.any(), Mockito.any(), Mockito.anyInt(), Mockito.anyInt(),
                Mockito.any(), Mockito.any(), Mockito.anyBoolean())).thenReturn(Multi.createFrom().items(chunks));
    }

    private static ChatEvent.Done done(List<ChatEvent> events) {
        return (ChatEvent.Done) events.get(events.size() - 1);
    }

    @Test
    void aReportAsksAFollowUpQuestionWithChoicesAndHidesTheMarker() {
        reportAssistantSays("Wie oft passiert das? [[choices: immer | manch", "mal | einmal]]");

        List<ChatEvent> events = report(start("de"), "Der Upload geht nicht");

        assertEquals("Wie oft passiert das?",
                events.stream()
                        .filter(ChatEvent.Text.class::isInstance)
                        .map(e -> ((ChatEvent.Text) e).text())
                        .collect(java.util.stream.Collectors.joining()));
        assertEquals(AnswerKind.REPORT_QUESTION, done(events).kind());
        assertEquals(List.of("immer", "manchmal", "einmal"), done(events).choices());
        assertNull(done(events).draft());
        Mockito.verifyNoInteractions(router, assistant);
    }

    @Test
    void theMarkerFirstOffersAScreenshotAndThenHandsOverTheDraft() {
        writer.answer("{\"topic\":\"RECEIPTS\",\"title\":\"Upload geht nicht\",\"description\":\"Nichts passiert.\"}");
        reportAssistantSays("Danke. [[report]]");
        Conversation conversation = start("de");

        List<ChatEvent> offer = report(conversation, "Der Upload geht nicht, immer");

        assertEquals(AnswerKind.REPORT_SCREENSHOT, done(offer).kind());
        assertNull(done(offer).draft());
        assertTrue(done(offer).choices().isEmpty());

        // The answer to the offer leads to the draft without asking the assistant again
        List<ChatEvent> events = report(conversation, "Ohne Screenshot");

        assertEquals(AnswerKind.REPORT_DRAFT, done(events).kind());
        assertEquals("Upload geht nicht", done(events).draft().title());
        assertEquals(Topic.RECEIPTS, done(events).draft().topic());
        assertTrue(done(events).choices().isEmpty());
        assertEquals(1, events.size());
        Mockito.verify(reportAssistant, Mockito.times(1))
                .ask(Mockito.any(), Mockito.any(), Mockito.anyInt(),
                        Mockito.anyInt(), Mockito.any(), Mockito.any(), Mockito.anyBoolean());
    }

    @Test
    void afterTheLastFollowUpTheScreenshotIsOfferedBeforeTheDraft() {
        writer.answer("{\"topic\":\"OTHER\",\"title\":\"Titel\",\"description\":\"Text\"}");
        reportAssistantSays("Danke.");
        Conversation conversation = start("de");

        // The first answer only asks for the description, then come three follow-up questions
        report(conversation, "Eins");
        report(conversation, "Zwei");
        report(conversation, "Drei");
        report(conversation, "Vier");

        assertEquals(AnswerKind.REPORT_SCREENSHOT, done(report(conversation, "Fünf")).kind());
        assertEquals(AnswerKind.REPORT_DRAFT, done(report(conversation, "Ohne Screenshot")).kind());
    }

    @Test
    void aCorrectionAfterTheDraftGoesBackToTheAssistantAndAsksNoScreenshotAgain() {
        // One draft after the offer and a second one for the correction
        String json = "{\"topic\":\"OTHER\",\"title\":\"Titel\",\"description\":\"Text\"}";
        writer.answer(json, json);
        reportAssistantSays("Danke. [[report]]");
        Conversation conversation = start("de");
        report(conversation, "Der Upload geht nicht");
        report(conversation, "Ohne Screenshot");

        List<ChatEvent> events = report(conversation, "Es passiert nur bei großen Dateien");

        assertEquals(AnswerKind.REPORT_DRAFT, done(events).kind());
    }

    @Test
    void aFailedDraftAfterTheOfferFailsTheAnswer() {
        writer.answer("kein json", "weiterhin kein json");
        reportAssistantSays("Danke. [[report]]");
        Conversation conversation = start("de");
        report(conversation, "Der Upload geht nicht");

        org.junit.jupiter.api.Assertions.assertThrows(
                app.hopps.chatbot.hoppler.shared.budget.LlmUnavailableException.class,
                () -> report(conversation, "Ohne Screenshot"));
    }

    private void explanationSays(String... chunks) {
        Mockito.when(assistant.explain(Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
                Mockito.anyBoolean())).thenReturn(Multi.createFrom().items(chunks));
    }

    private static String textOf(List<ChatEvent> events) {
        return events.stream()
                .filter(ChatEvent.Text.class::isInstance)
                .map(e -> ((ChatEvent.Text) e).text())
                .collect(java.util.stream.Collectors.joining());
    }

    @Test
    void aProblemEndsWithTheOfferToReportItOnlyOncePerConversation() {
        routerAnswers("{\"kind\":\"EXPLAIN\",\"articleIds\":[\"a-belege\"],\"topic\":\"RECEIPTS\",\"summary\":\"s\"}");
        Conversation conversation = start("de");

        explanationSays("Das lässt sich prüfen. [[sug", "gest:BUG]]");
        List<ChatEvent> first = ask(conversation, "Der Upload geht nicht");

        assertEquals("Das lässt sich prüfen.", textOf(first));
        assertEquals(AnswerKind.REPORT_SUGGESTION, done(first).kind());
        assertEquals(ReportType.BUG, done(first).suggest());

        explanationSays("Noch ein Versuch. [[suggest:BUG]]");
        List<ChatEvent> second = ask(conversation, "Es geht immer noch nicht");

        assertEquals("Noch ein Versuch.", textOf(second));
        assertEquals(AnswerKind.EXPLAIN, done(second).kind());
        assertNull(done(second).suggest());
    }

    @Test
    void anAnswerThatDoesNotKnowIsNeverTurnedIntoAnOffer() {
        routerAnswers("{\"kind\":\"EXPLAIN\",\"articleIds\":[],\"topic\":\"OTHER\",\"summary\":\"s\"}");
        explanationSays("Dazu liegen keine Informationen vor. [[unknown]] [[suggest:FEATURE]]");

        List<ChatEvent> events = ask(start("de"), "Kann hopps Kaffee kochen?");

        assertEquals(AnswerKind.UNKNOWN, done(events).kind());
        assertNull(done(events).suggest());
    }

    @Test
    void aModeWithoutAReportKindIsRefused() {
        var conversation = start("de");

        org.junit.jupiter.api.Assertions.assertThrows(jakarta.ws.rs.BadRequestException.class,
                () -> service.answer(conversation, CallerIdentity.anonymous(), "10.0.0.1", "Ich habe eine Beschwerde",
                        MessageMode.COMPLAINT));
        Mockito.verifyNoInteractions(reportAssistant);
    }
}
