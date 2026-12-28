package app.hopps.chatbot.hoppler.knowledge;

import app.hopps.chatbot.hoppler.shared.domain.ConversationChannel;

import java.util.List;
import java.util.Optional;
import java.util.Set;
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
 *            the ids of the entries of the channel, in the order of their labels
 * @param offered
 *            the ids of the entries the list shows; empty when it shows all of them. A shortlist shows some, the labels
 *            stay those of the full list
 */
public record KnowledgeIndex(String faq, String articles, List<String> faqIds, Set<String> offered) {

    public KnowledgeIndex {
        offered = offered == null ? Set.of() : Set.copyOf(offered);
    }

    public KnowledgeIndex(String faq, String articles, List<String> faqIds) {
        this(faq, articles, faqIds, Set.of());
    }

    private static final String PREFIX = "FAQ";
    private static final Pattern LABEL = Pattern.compile("(?i)\\s*FAQ\\s*0*(\\d+)\\s*");

    /** The lists for one channel: entries meant for the other channel are left out. */
    public static KnowledgeIndex of(Knowledge knowledge, ConversationChannel channel) {
        return of(knowledge, channel, null, null);
    }

    /**
     * The lists for one channel, limited to the given entries and articles. The labels count over all entries of the
     * channel, so an entry keeps its label whatever the shortlist is.
     *
     * @param faqIds
     *            the entries to show; null for all
     * @param articleIds
     *            the articles to show; null for all
     */
    public static KnowledgeIndex of(Knowledge knowledge, ConversationChannel channel, Set<String> faqIds,
            Set<String> articleIds) {
        List<FaqEntry> entries = knowledge.faqFor(channel);
        int digits = Math.max(2, String.valueOf(entries.size()).length());
        String faq = IntStream.range(0, entries.size())
                .filter(i -> faqIds == null || faqIds.contains(entries.get(i).id()))
                .mapToObj(i -> "- " + label(i, digits) + ": " + entries.get(i).question()
                        + entries.get(i)
                                .variants()
                                .stream()
                                .map(variant -> " | " + variant)
                                .collect(Collectors.joining()))
                .collect(Collectors.joining("\n"));
        String articles = knowledge.articlesFor(channel)
                .stream()
                .filter(article -> articleIds == null || articleIds.contains(article.id()))
                .map(article -> "- " + article.id() + ": " + article.title() + ". " + article.summary() + " ("
                        + article.topic() + ")")
                .collect(Collectors.joining("\n"));
        return new KnowledgeIndex(faq, articles, entries.stream().map(FaqEntry::id).toList(),
                faqIds == null ? Set.of() : faqIds);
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
        if (position < 0 || position >= faqIds.size()) {
            return Optional.empty();
        }
        String id = faqIds.get(position);
        return offered.isEmpty() || offered.contains(id) ? Optional.of(id) : Optional.empty();
    }

    /** Rough token count: one token per four characters. */
    public static int estimateTokens(String text) {
        return (text.length() + 3) / 4;
    }
}
