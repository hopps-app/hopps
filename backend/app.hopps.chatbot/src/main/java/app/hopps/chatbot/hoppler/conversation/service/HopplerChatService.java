package app.hopps.chatbot.hoppler.conversation.service;

import app.hopps.chatbot.hoppler.assistant.AssistantContext;
import app.hopps.chatbot.hoppler.assistant.ContextAssembler;
import app.hopps.chatbot.hoppler.assistant.HopplerAssistant;
import app.hopps.chatbot.hoppler.assistant.MarkerParser;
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
    private final Clock clock = Clock.systemUTC();

    public HopplerChatService(MessageRepository messages, HopplerLimits limits, TokenBudget budget,
            CallUsage usage, RoutingService routing, ContextAssembler assembler, HopplerAssistant assistant,
            KnowledgeCatalog catalog, QuestionLogService questionLog) {
        this.messages = messages;
        this.limits = limits;
        this.budget = budget;
        this.usage = usage;
        this.routing = routing;
        this.assembler = assembler;
        this.assistant = assistant;
        this.catalog = catalog;
        this.questionLog = questionLog;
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
            MessageMode mode, boolean explain) {
        // Reject what cannot be answered, before anything is sent
        if (text == null || text.isBlank()) {
            throw new BadRequestException("text is required");
        }
        if (mode != MessageMode.ASK) {
            throw new BadRequestException("Only mode ASK is available");
        }

        // Brakes: message length, messages per caller, size of the conversation, daily token budget
        limits.checkMessageLength(text);
        limits.checkMessage(caller, clientIp);
        limits.checkConversationSize(messages.countOf(conversation.getId()));
        budget.requireAvailable(conversation.getChannel());
        usage.start(conversation.getChannel());

        // The router decides between the stored FAQ answer and an explanation
        List<Message> history = messages.recent(conversation.getId(), ASSISTANT_MESSAGES);
        Route route = route(conversation, mode, explain, text, history);

        // A FAQ route only counts when the entry is offered in the channel and written in the person's language
        Optional<FaqEntry> faq = route.kind() == Route.Kind.FAQ
                ? catalog.faq(route.faqId(), conversation.getChannel())
                : Optional.empty();
        Optional<String> stored = faq.flatMap(entry -> entry.answerIn(conversation.getLang()));
        if (stored.isPresent()) {
            return storedAnswer(conversation, text, stored.get(), route, explain);
        }

        // Everything else is explained by the assistant from the selected material
        return explanation(conversation, caller, text, route, history, explain);
    }

    private Route route(Conversation conversation, MessageMode mode, boolean explain, String text,
            List<Message> history) {
        try {
            return routing.route(conversation.getChannel(), mode, explain, text,
                    format(history.subList(Math.max(0, history.size() - ROUTER_MESSAGES), history.size())));
        } catch (RuntimeException e) {
            throw unavailable(e);
        }
    }

    private Multi<ChatEvent> storedAnswer(Conversation conversation, String text, String answer, Route route,
            boolean explain) {
        String faqId = route.faqId();
        Instant now = clock.instant();
        messages.saveExchange(Message.question(conversation.getId(), text, now),
                Message.answer(conversation.getId(), answer, AnswerKind.FAQ, faqId, List.of(),
                        tokens(usage.inputTokens()),
                        tokens(usage.outputTokens()), now),
                now);
        logQuestion(conversation, route, AnswerKind.FAQ, faqId, explain);
        return Multi.createFrom().items(new ChatEvent.Text(answer), new ChatEvent.Done(AnswerKind.FAQ, faqId));
    }

    private Multi<ChatEvent> explanation(Conversation conversation, CallerIdentity caller, String text, Route route,
            List<Message> history, boolean explain) {
        AssistantContext context = assembler.assemble(conversation.getChannel(), route,
                messages.latestArticleIds(conversation.getId()), conversation.getLang());
        MarkerParser parser = new MarkerParser();
        StringBuilder answer = new StringBuilder();

        Multi<String> stream;
        try {
            stream = assistant.explain(text, context.material(), format(history), conversation.getChannel().name(),
                    conversation.getLang(), caller.isAuthenticated());
        } catch (RuntimeException e) {
            throw unavailable(e);
        }

        Multi<ChatEvent> chunks = stream.map(parser::accept)
                .filter(chunk -> !chunk.isEmpty())
                .invoke(answer::append)
                .map(ChatEvent.Text::new);
        Multi<ChatEvent> end = Uni.createFrom().item(() -> {
            String rest = parser.finish();
            answer.append(rest);
            AnswerKind kind = parser.unknown() ? AnswerKind.UNKNOWN : AnswerKind.EXPLAIN;
            Instant now = clock.instant();
            messages.saveExchange(Message.question(conversation.getId(), text, now),
                    Message.answer(conversation.getId(), answer.toString(), kind, null, context.articleIds(),
                            tokens(usage.inputTokens()), tokens(usage.outputTokens()), now),
                    now);
            logQuestion(conversation, route, kind, null, explain);
            return rest.isEmpty() ? List.<ChatEvent> of(new ChatEvent.Done(kind, null))
                    : List.<ChatEvent> of(new ChatEvent.Text(rest), new ChatEvent.Done(kind, null));
        })
                .runSubscriptionOn(Infrastructure.getDefaultWorkerPool())
                .onItem()
                .transformToMulti(
                        events -> Multi.createFrom().iterable(events));
        return Multi.createBy().concatenating().streams(chunks, end);
    }

    /**
     * Adds the question to the statistic. A repeated question that only asks for a longer explanation is not counted
     * again, and a failure to log never fails the answer.
     */
    private void logQuestion(Conversation conversation, Route route, AnswerKind kind, String faqId, boolean explain) {
        if (explain) {
            return;
        }
        try {
            questionLog.record(conversation.getChannel(), route, kind, faqId);
        } catch (RuntimeException e) {
            LOG.warn("The question could not be logged", e);
        }
    }

    /** The recent messages as text for a prompt, oldest first. */
    static String format(List<Message> history) {
        return history.stream()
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
