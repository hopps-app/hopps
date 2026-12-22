package app.hopps.chatbot.hoppler.knowledge;

import app.hopps.chatbot.hoppler.shared.domain.ConversationChannel;
import app.hopps.chatbot.hoppler.shared.domain.Topic;

import java.time.LocalDate;
import java.util.Set;

/**
 * A knowledge article: a simple guide to one function of hopps. The router sees only id, title, summary and topic, the
 * body goes to the model when the article was picked.
 *
 * @param channels
 *            the channels the article is offered in; empty means all of them
 */
public record Article(String id, String title, String summary, Topic topic, LocalDate updated, String body,
        Set<ConversationChannel> channels) {

    public Article {
        channels = channels == null ? Set.of() : Set.copyOf(channels);
    }

    /** An article offered in every channel. */
    public Article(String id, String title, String summary, Topic topic, LocalDate updated, String body) {
        this(id, title, summary, topic, updated, body, Set.of());
    }

    /** Whether the router may offer this article in the given channel. */
    public boolean visibleIn(ConversationChannel channel) {
        return channels.isEmpty() || channels.contains(channel);
    }
}
