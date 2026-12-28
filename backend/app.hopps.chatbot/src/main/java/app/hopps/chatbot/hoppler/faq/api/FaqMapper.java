package app.hopps.chatbot.hoppler.faq.api;

import app.hopps.chatbot.hoppler.faq.api.dto.FaqChangeResponse;
import app.hopps.chatbot.hoppler.faq.api.dto.FaqEntryRequest;
import app.hopps.chatbot.hoppler.faq.api.dto.FaqEntryResponse;
import app.hopps.chatbot.hoppler.faq.domain.FaqChange;
import app.hopps.chatbot.hoppler.faq.domain.StoredFaq;
import app.hopps.chatbot.hoppler.knowledge.FaqEntry;
import app.hopps.chatbot.hoppler.shared.domain.ConversationChannel;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

/** Between the request and response records and the entry of the knowledge. */
final class FaqMapper {

    private FaqMapper() {
    }

    static FaqEntry entry(FaqEntryRequest request, String id) {
        Map<String, String> answer = new HashMap<>();
        if (request.answerDe() != null) {
            answer.put("de", request.answerDe().strip());
        }
        if (request.answerEn() != null && !request.answerEn().isBlank()) {
            answer.put("en", request.answerEn().strip());
        }
        List<String> variants = request.variants() == null ? List.of()
                : request.variants().stream().map(v -> v == null ? "" : v.strip()).toList();
        var channels = request.channels() == null ? new HashSet<ConversationChannel>()
                : new HashSet<>(request.channels());
        return new FaqEntry(id, request.topic(), request.question() == null ? null : request.question().strip(),
                variants, answer, channels);
    }

    static FaqEntryResponse response(StoredFaq stored) {
        FaqEntry entry = stored.toEntry();
        return new FaqEntryResponse(entry.id(), entry.topic(), entry.question(), entry.variants(),
                entry.channels().stream().sorted().toList(), entry.answer().get("de"),
                entry.answerIn("en").orElse(null), stored.isActive(), stored.getCreatedAt(), stored.getUpdatedAt(),
                stored.getUpdatedBy());
    }

    static FaqChangeResponse change(FaqChange change) {
        return new FaqChangeResponse(change.getAction(), change.getChangedBy(), change.getChangedAt(),
                change.getBeforeState(), change.getAfterState());
    }
}
