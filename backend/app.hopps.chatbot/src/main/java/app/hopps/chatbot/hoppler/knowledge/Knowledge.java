package app.hopps.chatbot.hoppler.knowledge;

import java.util.List;

/** Everything the team wrote for Hoppler: the FAQ and the articles. */
public record Knowledge(List<FaqEntry> faq, List<Article> articles) {

    public Knowledge {
        faq = List.copyOf(faq);
        articles = List.copyOf(articles);
    }
}
