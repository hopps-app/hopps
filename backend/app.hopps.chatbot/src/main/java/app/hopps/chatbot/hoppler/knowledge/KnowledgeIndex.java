package app.hopps.chatbot.hoppler.knowledge;

import app.hopps.chatbot.hoppler.shared.domain.ConversationChannel;

import java.util.stream.Collectors;

/**
 * The two short lists the intent router reads: the FAQ with its questions and the articles with their summaries.
 */
public record KnowledgeIndex(String faq, String articles) {

    /** The lists for one channel: entries meant for the other channel are left out. */
    public static KnowledgeIndex of(Knowledge knowledge, ConversationChannel channel) {
        String faq = knowledge.faqFor(channel)
                .stream()
                .map(entry -> "- " + entry.id() + ": " + entry.question()
                        + entry.variants().stream().map(variant -> " | " + variant).collect(Collectors.joining()))
                .collect(Collectors.joining("\n"));
        String articles = knowledge.articlesFor(channel)
                .stream()
                .map(article -> "- " + article.id() + ": " + article.title() + ". " + article.summary() + " ("
                        + article.topic() + ")")
                .collect(Collectors.joining("\n"));
        return new KnowledgeIndex(faq, articles);
    }

    /** Rough token count: one token per four characters. */
    public static int estimateTokens(String text) {
        return (text.length() + 3) / 4;
    }
}
