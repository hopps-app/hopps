package app.hopps.chatbot.hoppler.knowledge;

import app.hopps.chatbot.hoppler.shared.domain.ConversationChannel;
import app.hopps.chatbot.hoppler.shared.domain.Topic;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * A prepared answer to a simple question, written by the team. The answer is sent verbatim.
 *
 * @param id
 *            stable id, also what the router answers with
 * @param variants
 *            other ways to ask the same, help the router to match
 * @param answer
 *            answer text per language code; German is required
 * @param channels
 *            the channels the entry is offered in; empty means all of them
 */
public record FaqEntry(String id, Topic topic, String question, List<String> variants, Map<String, String> answer,
        Set<ConversationChannel> channels) {

    public FaqEntry {
        variants = variants == null ? List.of() : List.copyOf(variants);
        answer = answer == null ? Map.of() : Map.copyOf(answer);
        channels = channels == null ? Set.of() : Set.copyOf(channels);
    }

    /** Whether the router may offer this entry in the given channel. */
    public boolean visibleIn(ConversationChannel channel) {
        return channels.isEmpty() || channels.contains(channel);
    }

    /** The answer in the given language, empty when the team has not written it. */
    public Optional<String> answerIn(String lang) {
        return Optional.ofNullable(answer.get(lang)).filter(text -> !text.isBlank());
    }
}
