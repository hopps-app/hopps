package app.hopps.chatbot.hoppler.assistant;

import app.hopps.chatbot.hoppler.shared.domain.Topic;

import java.util.List;

/**
 * The intent router's decision for one question.
 *
 * @param kind
 *            {@code FAQ} sends the stored answer, {@code EXPLAIN} lets the assistant explain
 * @param faqId
 *            the matched FAQ entry, only set for {@code FAQ}
 * @param articleIds
 *            up to three articles for an explanation, most relevant first
 * @param topic
 *            subject area of the question
 * @param summary
 *            one neutral sentence for the question log
 */
public record Route(Kind kind, String faqId, List<String> articleIds, Topic topic, String summary) {

    /**
     * {@code FAQ} sends the stored answer. {@code EXPLAIN} lets the assistant explain: the person asked for a longer
     * explanation, or the answer is not in the FAQ.
     */
    public enum Kind {
        FAQ, EXPLAIN
    }

    /** Used when the router gives no usable answer: explain with all articles. */
    public static Route fallback() {
        return new Route(Kind.EXPLAIN, null, List.of(), Topic.OTHER, "");
    }
}
