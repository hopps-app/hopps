package app.hopps.chatbot.hoppler.conversation.service;

import app.hopps.chatbot.hoppler.assistant.AssistantContext;
import app.hopps.chatbot.hoppler.assistant.ContextAssembler;
import app.hopps.chatbot.hoppler.assistant.HopplerAssistant;
import app.hopps.chatbot.hoppler.assistant.MarkerParser;
import app.hopps.chatbot.hoppler.assistant.ReportMarkerParser;
import app.hopps.chatbot.hoppler.assistant.Route;
import app.hopps.chatbot.hoppler.assistant.RoutingService;
import app.hopps.chatbot.hoppler.conversation.domain.AnswerKind;
import app.hopps.chatbot.hoppler.conversation.domain.Message;
import app.hopps.chatbot.hoppler.conversation.domain.Conversation;
import app.hopps.chatbot.hoppler.conversation.domain.MessageRole;
import app.hopps.chatbot.hoppler.conversation.repository.MessageRepository;
import app.hopps.chatbot.hoppler.knowledge.FaqEntry;
import app.hopps.chatbot.hoppler.knowledge.KnowledgeCatalog;
import app.hopps.chatbot.hoppler.question.service.QuestionLogService;
import app.hopps.chatbot.hoppler.report.domain.ReportSource;
import app.hopps.chatbot.hoppler.report.kind.ReportContact;
import app.hopps.chatbot.hoppler.report.kind.ReportContext;
import app.hopps.chatbot.hoppler.report.kind.ReportDraft;
import app.hopps.chatbot.hoppler.report.kind.ReportKind;
import app.hopps.chatbot.hoppler.report.kind.ReportKinds;
import app.hopps.chatbot.hoppler.report.service.ReportAssistant;
import app.hopps.chatbot.hoppler.report.service.AttachmentService;
import app.hopps.chatbot.hoppler.shared.domain.ReportType;
import app.hopps.chatbot.hoppler.report.service.ReportDraftException;
import app.hopps.chatbot.hoppler.shared.budget.CallUsage;
import app.hopps.chatbot.hoppler.shared.budget.LlmUnavailableException;
import app.hopps.chatbot.hoppler.shared.budget.TokenBudget;
import app.hopps.chatbot.hoppler.shared.domain.MessageMode;
import app.hopps.chatbot.hoppler.shared.ratelimit.HopplerLimits;
import app.hopps.chatbot.hoppler.shared.security.CallerIdentity;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;
import io.smallrye.mutiny.infrastructure.Infrastructure;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.BadRequestException;
import org.jboss.logging.Logger;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Answers one message of a conversation: checks the limits, lets the router decide, then either sends the stored FAQ
 * answer or streams an explanation of the assistant. The question and the answer are stored together once the answer is
 * complete, so a broken answer leaves nothing behind.
 */
@ApplicationScoped
public class HopplerChatService {

    private static final Logger LOG = Logger.getLogger(HopplerChatService.class);

    /** Messages the router reads. */
    static final int ROUTER_MESSAGES = 4;
    /** Messages the assistant reads. */
    static final int ASSISTANT_MESSAGES = 10;

    private final MessageRepository messages;
    private final HopplerLimits limits;
    private final TokenBudget budget;
    private final CallUsage usage;
    private final RoutingService routing;
    private final ContextAssembler assembler;
    private final HopplerAssistant assistant;
    private final KnowledgeCatalog catalog;
    private final QuestionLogService questionLog;
    private final ReportKinds reportKinds;
    private final ReportAssistant reportAssistant;
    private final AttachmentService attachments;
    private final Clock clock = Clock.systemUTC();

    public HopplerChatService(MessageRepository messages, HopplerLimits limits, TokenBudget budget,
            CallUsage usage, RoutingService routing, ContextAssembler assembler, HopplerAssistant assistant,
            KnowledgeCatalog catalog, QuestionLogService questionLog, ReportKinds reportKinds,
            ReportAssistant reportAssistant, AttachmentService attachments) {
        this.messages = messages;
        this.limits = limits;
        this.budget = budget;
        this.usage = usage;
        this.routing = routing;
        this.assembler = assembler;
        this.assistant = assistant;
        this.catalog = catalog;
        this.questionLog = questionLog;
        this.reportKinds = reportKinds;
        this.reportAssistant = reportAssistant;
        this.attachments = attachments;
    }

    /**
     * Checks the message and decides how to answer. Everything that can fail with an HTTP status happens here, before
     * the first byte of the answer is sent.
     *
     * @return the answer: text chunks followed by one {@link ChatEvent.Done}
     *
     * @throws BadRequestException
     *             for an empty or too long message and for modes that are not available yet
     */
    public Multi<ChatEvent> answer(Conversation conversation, CallerIdentity caller, String clientIp, String text,
            MessageMode mode) {
        // Reject what cannot be answered, before anything is sent
        if (text == null || text.isBlank()) {
            throw new BadRequestException("text is required");
        }
        // A report mode needs a report kind; a plain question does not
        Optional<ReportKind> reportKind = reportKinds.forMode(mode);
        if (mode != MessageMode.ASK && reportKind.isEmpty()) {
            throw new BadRequestException("Mode " + mode + " is not available");
        }

        // Brakes: message length, messages per caller, size of the conversation, daily token budget
        limits.checkMessageLength(text);
        limits.checkMessage(caller, clientIp);
        limits.checkConversationSize(messages.countOf(conversation.getId()));
        budget.requireAvailable(conversation.getChannel());
        usage.start(conversation.getChannel());

        List<Message> history = messages.recent(conversation.getId(), ASSISTANT_MESSAGES);

        // In report mode the report assistant leads the conversation, no router and no knowledge
        if (reportKind.isPresent()) {
            return reportAnswer(conversation, caller, text, reportKind.get(), history);
        }

        // The router decides between the stored FAQ answer and an explanation
        Route route = route(conversation, mode, text, history);

        // A FAQ route only counts when the entry is offered in the channel and written in the person's language
        Optional<FaqEntry> faq = route.kind() == Route.Kind.FAQ
                ? catalog.faq(route.faqId(), conversation.getChannel())
                : Optional.empty();
        Optional<String> stored = faq.flatMap(entry -> entry.answerIn(conversation.getLang()));
        if (stored.isPresent()) {
            return storedAnswer(conversation, text, stored.get(), route);
        }

        // Everything else is explained by the assistant from the selected material
        return explanation(conversation, caller, text, route, history);
    }

    private Route route(Conversation conversation, MessageMode mode, String text,
            List<Message> history) {
        try {
            return routing.route(conversation.getChannel(), mode, text,
                    format(history.subList(Math.max(0, history.size() - ROUTER_MESSAGES), history.size())));
        } catch (RuntimeException e) {
            throw unavailable(e);
        }
    }

    private Multi<ChatEvent> storedAnswer(Conversation conversation, String text, String answer, Route route) {
        String faqId = route.faqId();
        Instant now = clock.instant();
        messages.saveExchange(Message.question(conversation.getId(), text, now),
                Message.answer(conversation.getId(), answer, AnswerKind.FAQ, faqId, List.of(),
                        tokens(usage.inputTokens()),
                        tokens(usage.outputTokens()), now),
                now);
        logQuestion(conversation, route, AnswerKind.FAQ, faqId);
        return Multi.createFrom().items(new ChatEvent.Text(answer), new ChatEvent.Done(AnswerKind.FAQ, faqId));
    }

    private Multi<ChatEvent> explanation(Conversation conversation, CallerIdentity caller, String text, Route route,
            List<Message> history) {
        AssistantContext context = assembler.assemble(conversation.getChannel(), route,
                messages.latestArticleIds(conversation.getId()), conversation.getLang());
        MarkerParser parser = new MarkerParser();
        ReportMarkerParser suggestions = new ReportMarkerParser();
        StringBuilder answer = new StringBuilder();

        Multi<String> stream;
        try {
            stream = assistant.explain(text, context.material(), format(history), conversation.getChannel().name(),
                    conversation.getLang(), caller.isAuthenticated());
        } catch (RuntimeException e) {
            throw unavailable(e);
        }

        // The text goes out while it is written, without the markers the assistant puts into it
        Multi<ChatEvent> chunks = stream.map(parser::accept)
                .map(suggestions::accept)
                .filter(chunk -> !chunk.isEmpty())
                .invoke(answer::append)
                .map(ChatEvent.Text::new);
        // When the text is complete the answer is stored and logged, which touches the database
        Multi<ChatEvent> end = Uni.createFrom()
                .item(() -> finishExplanation(conversation, text, route, context, parser, suggestions, answer))
                .runSubscriptionOn(Infrastructure.getDefaultWorkerPool())
                .onItem()
                .transformToMulti(events -> Multi.createFrom().iterable(events));
        return Multi.createBy().concatenating().streams(chunks, end);
    }

    /**
     * Ends an explanation: flushes the markers still held back, decides the kind of the answer, stores the exchange and
     * logs the question.
     *
     * @return the last text, if any was held back, and the {@code done} event
     */
    private List<ChatEvent> finishExplanation(Conversation conversation, String text, Route route,
            AssistantContext context, MarkerParser parser, ReportMarkerParser suggestions, StringBuilder answer) {
        String rest = suggestions.accept(parser.finish()) + suggestions.finish();
        answer.append(rest);

        // An unknown answer is never turned into a report offer, and the offer comes once per conversation
        ReportType suggested = !parser.unknown() && canSuggest(conversation, suggestions.suggested())
                ? suggestions.suggested()
                : null;
        AnswerKind kind = parser.unknown() ? AnswerKind.UNKNOWN
                : suggested != null ? AnswerKind.REPORT_SUGGESTION : AnswerKind.EXPLAIN;

        // The question log has only FAQ, EXPLAIN and UNKNOWN: an explanation with a report offer is logged as EXPLAIN
        AnswerKind logged = kind == AnswerKind.REPORT_SUGGESTION ? AnswerKind.EXPLAIN : kind;
        Long logId = logQuestion(conversation, route, logged, null);

        Instant now = clock.instant();
        Message reply = Message.answer(conversation.getId(), answer.toString(), kind, null, context.articleIds(),
                tokens(usage.inputTokens()), tokens(usage.outputTokens()), now);
        if (kind == AnswerKind.UNKNOWN) {
            // Forwarding the question to the team marks this row of the log
            reply.linkQuestionLog(logId);
        }
        messages.saveExchange(Message.question(conversation.getId(), text, now), reply, now);

        ChatEvent done = new ChatEvent.Done(kind, null, List.of(), null, suggested);
        return rest.isEmpty() ? List.<ChatEvent> of(done) : List.<ChatEvent> of(new ChatEvent.Text(rest), done);
    }

    /** Whether the report offer may be made: a kind that exists and no offer yet in this conversation. */
    private boolean canSuggest(Conversation conversation, ReportType type) {
        return type != null && reportKinds.forMode(MessageMode.valueOf(type.name())).isPresent()
                && !messages.hasAnswerOfKind(conversation.getId(), AnswerKind.REPORT_SUGGESTION);
    }

    /**
     * Asks the next follow-up question of the report kind or, when the person said enough or the questions are used up,
     * hands over the draft of the report. Nothing is sent to the team: the person checks the draft first.
     */
    private Multi<ChatEvent> reportAnswer(Conversation conversation, CallerIdentity caller, String text,
            ReportKind kind, List<Message> history) {
        // Follow-up questions after the first description. The first question only asks for that description, so it
        // does not count. Once the kind's limit is reached the next answer is the draft.
        // Right after the screenshot offer the person has chosen, so the draft follows without another question
        if (!history.isEmpty() && history.get(history.size() - 1).getKind() == AnswerKind.REPORT_SCREENSHOT) {
            return draftAfterOffer(conversation, caller, text, kind, history);
        }
        long questions = history.stream().filter(message -> message.getKind() == AnswerKind.REPORT_QUESTION).count();
        int asked = (int) Math.max(0, questions - 1);
        boolean lastQuestion = asked >= kind.flow().maxFollowUps();
        ReportMarkerParser parser = new ReportMarkerParser();
        StringBuilder answer = new StringBuilder();

        // The assistant asks the next question, or ends with [[report]] when it has enough
        Multi<String> stream;
        try {
            stream = reportAssistant.ask(text, kind.flow().followUpInstructions(), kind.flow().maxFollowUps(), asked,
                    format(history), conversation.getLang(), caller.isAuthenticated());
        } catch (RuntimeException e) {
            throw unavailable(e);
        }

        // Stream the text without markers
        Multi<ChatEvent> chunks = stream.map(parser::accept)
                .filter(chunk -> !chunk.isEmpty())
                .invoke(answer::append)
                .map(ChatEvent.Text::new);

        // After the last chunk: write the draft if due, store the exchange, send done (blocking, so on a worker)
        Multi<ChatEvent> end = Uni.createFrom().item(() -> {
            String rest = parser.finish();
            answer.append(rest);
            boolean draftDue = parser.reportRequested() || lastQuestion;
            // A screenshot helps, so it is offered once before the draft, unless there is one already
            boolean offerScreenshot = draftDue && kind.flow().acceptsScreenshots()
                    && !messages.hasAnswerOfKind(conversation.getId(), AnswerKind.REPORT_SCREENSHOT)
                    && attachments.unboundIds(conversation.getId()).isEmpty();
            // No draft also when the writer failed: the conversation then simply goes on
            ReportDraft draft = draftDue && !offerScreenshot
                    ? draft(kind, conversation, caller, history, text, answer.toString())
                    : null;
            AnswerKind answerKind = offerScreenshot ? AnswerKind.REPORT_SCREENSHOT
                    : draft == null ? AnswerKind.REPORT_QUESTION : AnswerKind.REPORT_DRAFT;
            Instant now = clock.instant();
            messages.saveExchange(Message.question(conversation.getId(), text, now),
                    Message.answer(conversation.getId(), answer.toString(), answerKind, null, List.of(),
                            tokens(usage.inputTokens()), tokens(usage.outputTokens()), now),
                    now);
            ChatEvent done = new ChatEvent.Done(answerKind, null,
                    draft == null && !offerScreenshot ? parser.choices() : List.of(), draft);
            return rest.isEmpty() ? List.<ChatEvent> of(done) : List.<ChatEvent> of(new ChatEvent.Text(rest), done);
        })
                .runSubscriptionOn(Infrastructure.getDefaultWorkerPool())
                .onItem()
                .transformToMulti(events -> Multi.createFrom().iterable(events));
        return Multi.createBy().concatenating().streams(chunks, end);
    }

    /**
     * The person answered the screenshot offer, with or without screenshots: the draft is written from the
     * conversation, no further question. The draft has no text of its own, the card says what it is.
     */
    private Multi<ChatEvent> draftAfterOffer(Conversation conversation, CallerIdentity caller, String text,
            ReportKind kind, List<Message> history) {
        return Uni.createFrom().item(() -> {
            ReportDraft draft = draft(kind, conversation, caller, history, text, "");
            if (draft == null) {
                throw unavailable(new ReportDraftException("The writer gave no usable draft"));
            }
            Instant now = clock.instant();
            messages.saveExchange(Message.question(conversation.getId(), text, now),
                    Message.answer(conversation.getId(), "", AnswerKind.REPORT_DRAFT, null, List.of(),
                            tokens(usage.inputTokens()), tokens(usage.outputTokens()), now),
                    now);
            return (ChatEvent) new ChatEvent.Done(AnswerKind.REPORT_DRAFT, null, List.of(), draft);
        })
                .runSubscriptionOn(Infrastructure.getDefaultWorkerPool())
                .toMulti();
    }

    /** The draft of the kind from the conversation so far; {@code null} when the model gave no usable draft. */
    private ReportDraft draft(ReportKind kind, Conversation conversation, CallerIdentity caller, List<Message> history,
            String text, String reply) {
        String transcript = format(history) + (history.isEmpty() ? "" : "\n") + "Person: " + text + "\nHoppler: "
                + reply;
        ReportContact contact = new ReportContact(
                caller.isAuthenticated() ? ReportSource.LOGIN : ReportSource.WEBSITE, caller.name(), caller.email(),
                conversation.getOrgName(), conversation.getOrgId(), caller.sub());
        try {
            return kind.draft(new ReportContext(conversation.getId(), conversation.getChannel(),
                    conversation.getLang(), transcript, contact, attachments.unboundIds(conversation.getId()), null));
        } catch (ReportDraftException e) {
            LOG.warn("The draft of the report failed, the assistant asks again", e);
            return null;
        }
    }

    /**
     * Adds the question to the statistic. A failure to log never fails the answer.
     *
     * @return the row of the log, {@code null} when it could not be written
     */
    private Long logQuestion(Conversation conversation, Route route, AnswerKind kind, String faqId) {
        try {
            return questionLog.record(conversation.getChannel(), route, kind, faqId);
        } catch (RuntimeException e) {
            LOG.warn("The question could not be logged", e);
            return null;
        }
    }

    /** The recent messages as text for a prompt, oldest first. */
    static String format(List<Message> history) {
        return history.stream()
                .filter(message -> !message.getContent().isBlank())
                .map(message -> (message.getRole() == MessageRole.USER ? "Person: " : "Hoppler: ")
                        + message.getContent())
                .collect(Collectors.joining("\n"));
    }

    private static Integer tokens(long count) {
        return Math.toIntExact(Math.min(count, Integer.MAX_VALUE));
    }

    private static LlmUnavailableException unavailable(RuntimeException cause) {
        LOG.warn("The language model did not answer", cause);
        return new LlmUnavailableException();
    }
}
