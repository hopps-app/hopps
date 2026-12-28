package app.hopps.chatbot.hoppler.forward.service;

import app.hopps.chatbot.hoppler.faq.domain.StoredFaq;
import app.hopps.chatbot.hoppler.faq.repository.StoredFaqRepository;
import app.hopps.chatbot.hoppler.forward.api.dto.MyQuestionDetail;
import app.hopps.chatbot.hoppler.forward.api.dto.MyQuestionItem;
import app.hopps.chatbot.hoppler.forward.domain.ForwardedQuestion;
import app.hopps.chatbot.hoppler.forward.repository.ForwardedQuestionRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.NotFoundException;

import java.util.List;
import java.util.UUID;

/** The reports a logged-in person sent, and the answers the team gave to their questions. */
@ApplicationScoped
public class MyQuestionService {

    /** The most reports the list holds, newest first. */
    static final int LIST_SIZE = 50;

    /** The characters of the description the list shows. */
    static final int EXCERPT_CHARS = 160;

    private final ForwardedQuestionRepository reports;
    private final StoredFaqRepository faq;

    public MyQuestionService(ForwardedQuestionRepository reports, StoredFaqRepository faq) {
        this.reports = reports;
        this.faq = faq;
    }

    @Transactional
    public List<MyQuestionItem> list(String userSub) {
        return reports.findByUser(userSub, LIST_SIZE).stream().map(MyQuestionService::item).toList();
    }

    /**
     * @throws NotFoundException
     *             when there is no such report or it belongs to someone else, so ids of others are not confirmed
     */
    @Transactional
    public MyQuestionDetail get(String userSub, UUID id, String lang) {
        ForwardedQuestion report = reports.findById(id);
        if (report == null || report.getUserSub() == null || !report.getUserSub().equals(userSub)) {
            throw new NotFoundException();
        }
        return new MyQuestionDetail(report.getId(), report.getTopic(), report.getStatus(),
                report.getTitle(), report.getDescription(), answer(report, lang), report.getCreatedAt(),
                report.getUpdatedAt(), report.getDoneAt(), report.getAnsweredAt());
    }

    private String answer(ForwardedQuestion report, String lang) {
        if (report.getAnsweredAt() == null) {
            return null;
        }
        if (report.getAnswerText() != null) {
            return report.getAnswerText();
        }
        StoredFaq entry = report.getFaqEntryId() == null ? null : faq.findById(report.getFaqEntryId());
        if (entry == null) {
            return null;
        }
        var toEntry = entry.toEntry();
        return toEntry.answerIn(lang).or(() -> toEntry.answerIn("de")).orElse(null);
    }

    private static MyQuestionItem item(ForwardedQuestion report) {
        return new MyQuestionItem(report.getId(), report.getTopic(), report.getStatus(),
                report.getTitle(), excerpt(report.getDescription()), report.getAnsweredAt() != null,
                report.getCreatedAt(), report.getUpdatedAt());
    }

    /** The first characters of the text with its line breaks and runs of blanks folded into single blanks. */
    static String excerpt(String text) {
        String flat = text == null ? "" : text.strip().replaceAll("\\s+", " ");
        return flat.length() <= EXCERPT_CHARS ? flat : flat.substring(0, EXCERPT_CHARS).stripTrailing() + "…";
    }
}
