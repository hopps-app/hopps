package app.hopps.chatbot.hoppler.question.service;

import app.hopps.chatbot.hoppler.assistant.Route;
import app.hopps.chatbot.hoppler.conversation.domain.AnswerKind;
import app.hopps.chatbot.hoppler.question.domain.QuestionLogEntry;
import app.hopps.chatbot.hoppler.question.repository.QuestionLogRepository;
import app.hopps.chatbot.hoppler.shared.domain.ConversationChannel;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import java.time.Clock;
import java.util.regex.Pattern;

/**
 * Writes one row per question into the question log. The summary comes from the router, which is told to leave out
 * names and amounts; e-mail addresses and long numbers are removed here as well, so a slip of the model never reaches
 * the statistic.
 */
@ApplicationScoped
public class QuestionLogService {

    private static final Pattern EMAIL = Pattern.compile("\\S+@\\S+");
    private static final Pattern LONG_NUMBER = Pattern.compile("\\d[\\d .-]{5,}\\d");
    private static final String REMOVED = "[entfernt]";

    private final QuestionLogRepository entries;
    private final Clock clock = Clock.systemUTC();

    public QuestionLogService(QuestionLogRepository entries) {
        this.entries = entries;
    }

    /**
     * @param kind
     *            how the question was answered
     * @param faqId
     *            the FAQ entry, only for {@code FAQ}
     */
    @Transactional
    public Long record(ConversationChannel channel, Route route, AnswerKind kind, String faqId) {
        var entry = new QuestionLogEntry(channel, route.topic(), kind, faqId, clean(route.summary()), clock.instant());
        entries.persist(entry);
        return entry.getId();
    }

    /**
     * Marks the question as forwarded to the team.
     *
     * @return {@code false} when the question was already forwarded, or the row is gone
     */
    @Transactional
    public boolean markForwarded(Long id) {
        var entry = entries.findById(id);
        if (entry == null || entry.isForwarded()) {
            return false;
        }
        entry.markForwarded();
        return true;
    }

    static String clean(String summary) {
        String text = summary == null ? "" : summary.strip();
        text = EMAIL.matcher(text).replaceAll(REMOVED);
        return LONG_NUMBER.matcher(text).replaceAll(REMOVED);
    }
}
