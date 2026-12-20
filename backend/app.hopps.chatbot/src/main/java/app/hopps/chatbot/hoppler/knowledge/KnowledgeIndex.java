package app.hopps.chatbot.hoppler.knowledge;

import java.util.stream.Collectors;

/**
 * The two short lists the intent router reads: the FAQ with its questions and the articles with their summaries. The
 * router never sees an answer or an article body.
 */
public record KnowledgeIndex(String faq, String articles) {

    public static KnowledgeIndex of(Knowledge knowledge) {
        String faq = knowledge.faq()
                .stream()
                .map(entry -> "- " + entry.id() + ": " + entry.question()
                        + entry.variants().stream().map(variant -> " | " + variant).collect(Collectors.joining()))
                .collect(Collectors.joining("\n"));
        String articles = knowledge.articles()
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
