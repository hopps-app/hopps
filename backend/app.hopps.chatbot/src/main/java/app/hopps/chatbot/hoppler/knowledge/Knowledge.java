package app.hopps.chatbot.hoppler.knowledge;

import app.hopps.chatbot.hoppler.shared.domain.ConversationChannel;

import java.util.List;

/** Everything the team wrote for Hoppler: the FAQ and the articles. */
public record Knowledge(List<FaqEntry> faq, List<Article> articles) {

    public Knowledge {
        faq = List.copyOf(faq);
        articles = List.copyOf(articles);
    }

    /** The articles offered in the given channel. */
    public List<Article> articlesFor(ConversationChannel channel) {
        return articles.stream().filter(article -> article.visibleIn(channel)).toList();
    }

    /** The FAQ entries offered in the given channel. */
    public List<FaqEntry> faqFor(ConversationChannel channel) {
        return faq.stream().filter(entry -> entry.visibleIn(channel)).toList();
    }
}
