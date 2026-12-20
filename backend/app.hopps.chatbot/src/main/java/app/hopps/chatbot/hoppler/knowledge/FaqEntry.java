package app.hopps.chatbot.hoppler.knowledge;

import app.hopps.chatbot.hoppler.shared.domain.Topic;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A prepared answer to a simple question, written by the team. The answer is sent verbatim.
 *
 * @param id
 *            stable id, also what the router answers with
 * @param variants
 *            other ways to ask the same, help the router to match
 * @param answer
 *            answer text per language code; German is required
 */
public record FaqEntry(String id, Topic topic, String question, List<String> variants, Map<String, String> answer) {

    public FaqEntry {
        variants = variants == null ? List.of() : List.copyOf(variants);
        answer = answer == null ? Map.of() : Map.copyOf(answer);
    }

    /** The answer in the given language, empty when the team has not written it. */
    public Optional<String> answerIn(String lang) {
        return Optional.ofNullable(answer.get(lang)).filter(text -> !text.isBlank());
    }
}
