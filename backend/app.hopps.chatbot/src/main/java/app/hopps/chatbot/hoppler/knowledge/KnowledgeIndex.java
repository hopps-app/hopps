package app.hopps.chatbot.hoppler.knowledge;

import app.hopps.chatbot.hoppler.shared.domain.ConversationChannel;

import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * The two short lists the intent router reads: the FAQ with its questions and the articles with their summaries.
 * <p>
 * The router names a FAQ entry by a short label in the order of the list ({@code FAQ01}, {@code FAQ02}, ...), not by
 * its id. A random id would be easy to mistype and costs tokens; {@code faqIds} translates a label back.
 *
 * @param faq
 *            one line per entry: {@code FAQ01: question | variant | variant}
 * @param articles
 *            one line per article
 * @param faqIds
 *            the ids of the listed entries, in the order of their labels
 */
public record KnowledgeIndex(String faq, String articles, List<String> faqIds) {

    private static final String PREFIX = "FAQ";
    private static final Pattern LABEL = Pattern.compile("(?i)\\s*FAQ\\s*0*(\\d+)\\s*");

    /** The lists for one channel: entries meant for the other channel are left out. */
    public static KnowledgeIndex of(Knowledge knowledge, ConversationChannel channel) {
        List<FaqEntry> entries = knowledge.faqFor(channel);
        int digits = Math.max(2, String.valueOf(entries.size()).length());
        String faq = IntStream.range(0, entries.size())
                .mapToObj(i -> "- " + label(i, digits) + ": " + entries.get(i).question()
                        + entries.get(i)
                                .variants()
                                .stream()
                                .map(variant -> " | " + variant)
                                .collect(Collectors.joining()))
                .collect(Collectors.joining("\n"));
        String articles = knowledge.articlesFor(channel)
                .stream()
                .map(article -> "- " + article.id() + ": " + article.title() + ". " + article.summary() + " ("
                        + article.topic() + ")")
                .collect(Collectors.joining("\n"));
        return new KnowledgeIndex(faq, articles, entries.stream().map(FaqEntry::id).toList());
    }

    private static String label(int position, int digits) {
        return PREFIX + String.format("%0" + digits + "d", position + 1);
    }

    /** The label the list gives an entry, for example {@code FAQ07}; empty when the entry is not listed. */
    public Optional<String> labelOf(String faqId) {
        int position = faqIds.indexOf(faqId);
        return position < 0 ? Optional.empty()
                : Optional.of(label(position, Math.max(2, String.valueOf(faqIds.size()).length())));
    }

    /** The id behind a label of the router, whatever its case or leading zeros; empty when no entry has it. */
    public Optional<String> faqIdOf(String label) {
        if (label == null) {
            return Optional.empty();
        }
        Matcher matcher = LABEL.matcher(label);
        if (!matcher.matches() || matcher.group(1).length() > 6) {
            return Optional.empty();
        }
        int position = Integer.parseInt(matcher.group(1)) - 1;
        return position >= 0 && position < faqIds.size() ? Optional.of(faqIds.get(position)) : Optional.empty();
    }

    /** Rough token count: one token per four characters. */
    public static int estimateTokens(String text) {
        return (text.length() + 3) / 4;
    }
}
