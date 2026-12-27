package app.hopps.chatbot.hoppler.knowledge;

import app.hopps.chatbot.hoppler.shared.config.HopplerConfig;
import app.hopps.chatbot.hoppler.shared.domain.ConversationChannel;
import app.hopps.chatbot.hoppler.shared.domain.Topic;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLMapper;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Reads {@code faq.yaml} and the {@code *.md} articles and checks them. All problems are collected, so one start shows
 * everything that has to be fixed.
 */
public class KnowledgeLoader {

    public static final String FAQ_FILE = "faq.yaml";
    static final Set<String> ANSWER_LANGUAGES = Set.of("de", "en");
    private static final Pattern ID = Pattern.compile("[a-z0-9]+(-[a-z0-9]+)*");
    private static final ObjectMapper YAML = new YAMLMapper();

    /** Size limits, see {@link HopplerConfig.Knowledge}. */
    public record Limits(int articleMaxChars, int faqIndexMaxTokens, int articleIndexMaxTokens) {

        public static Limits from(HopplerConfig.Knowledge config) {
            return new Limits(config.articleMaxChars(), config.faqIndexMaxTokens(), config.articleIndexMaxTokens());
        }
    }

    private record RawFaq(String id, String topic, String question, List<String> variants, Map<String, String> answer,
            List<String> channels) {
    }

    private record RawFrontMatter(String title, String summary, String topic, String updated,
            List<String> channels) {
    }

    private final KnowledgeSource source;
    private final Limits limits;

    public KnowledgeLoader(KnowledgeSource source, Limits limits) {
        this.source = source;
        this.limits = limits;
    }

    /** Loads and validates everything: the FAQ from {@code faq.yaml} and the articles. */
    public Knowledge load() {
        List<String> problems = new ArrayList<>();
        List<FaqEntry> faq = loadFaq(problems);
        return build(faq, problems);
    }

    /** Loads the articles and combines them with a FAQ that comes from somewhere else, the database. */
    public Knowledge loadWith(List<FaqEntry> faq) {
        return build(faq, new ArrayList<>());
    }

    private Knowledge build(List<FaqEntry> faq, List<String> problems) {
        List<Article> articles = loadArticles(problems);
        Knowledge knowledge = new Knowledge(faq, articles);
        problems.addAll(budgetProblems(knowledge));
        if (!problems.isEmpty()) {
            throw new KnowledgeException(problems);
        }
        return knowledge;
    }

    /** The lists the router reads must stay within their token budget in every channel. */
    public List<String> budgetProblems(Knowledge knowledge) {
        List<String> problems = new ArrayList<>();
        for (ConversationChannel channel : ConversationChannel.values()) {
            KnowledgeIndex index = KnowledgeIndex.of(knowledge, channel);
            checkIndex("FAQ index for " + channel, index.faq(), limits.faqIndexMaxTokens(), problems);
            checkIndex("Article index for " + channel, index.articles(), limits.articleIndexMaxTokens(), problems);
        }
        return problems;
    }

    private List<FaqEntry> loadFaq(List<String> problems) {
        Optional<String> text = source.read(FAQ_FILE);
        if (text.isEmpty()) {
            problems.add(FAQ_FILE + " is missing");
            return List.of();
        }
        List<RawFaq> raw;
        try {
            JsonNode tree = YAML.readTree(text.get());
            if (tree == null || tree.isMissingNode() || tree.isNull()) {
                return List.of();
            }
            raw = YAML.convertValue(tree, new TypeReference<List<RawFaq>>() {
            });
        } catch (Exception e) {
            problems.add(FAQ_FILE + " cannot be read: " + firstLine(e));
            return List.of();
        }

        List<FaqEntry> entries = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        for (int i = 0; i < raw.size(); i++) {
            RawFaq entry = raw.get(i);
            String where = FAQ_FILE + " entry " + (i + 1) + (entry.id() == null ? "" : " (" + entry.id() + ")");
            if (!validId(entry.id())) {
                problems.add(where + ": id must be lower case words joined by hyphens");
            } else if (!ids.add(entry.id())) {
                problems.add(where + ": duplicate id");
            }
            if (blank(entry.question())) {
                problems.add(where + ": question is missing");
            }
            Topic topic = topic(entry.topic(), where, problems);
            Map<String, String> answer = entry.answer() == null ? Map.of() : entry.answer();
            if (blank(answer.get("de"))) {
                problems.add(where + ": answer.de is required");
            }
            for (var language : answer.entrySet()) {
                if (!ANSWER_LANGUAGES.contains(language.getKey())) {
                    problems.add(
                            where + ": answer language '" + language.getKey() + "' is not one of " + ANSWER_LANGUAGES);
                } else if (blank(language.getValue())) {
                    problems.add(where + ": answer." + language.getKey() + " is empty");
                }
            }
            if (entry.variants() != null && entry.variants().stream().anyMatch(KnowledgeLoader::blank)) {
                problems.add(where + ": a variant is empty");
            }
            Set<ConversationChannel> channels = channels(entry.channels(), where, problems);
            if (topic != null) {
                entries.add(new FaqEntry(entry.id(), topic, entry.question(), entry.variants(), answer, channels));
            }
        }
        return entries;
    }

    private List<Article> loadArticles(List<String> problems) {
        List<Article> articles = new ArrayList<>();
        for (String fileName : source.fileNames()) {
            if (fileName.equals(FAQ_FILE)) {
                continue;
            }
            if (!fileName.endsWith(".md")) {
                problems.add(fileName + ": unknown file, only " + FAQ_FILE + " and *.md are allowed");
                continue;
            }
            parseArticle(fileName, problems).ifPresent(articles::add);
        }
        return articles;
    }

    private Optional<Article> parseArticle(String fileName, List<String> problems) {
        String id = fileName.substring(0, fileName.length() - ".md".length());
        if (!validId(id)) {
            problems.add(fileName + ": the file name must be lower case words joined by hyphens");
            return Optional.empty();
        }
        String text = source.read(fileName).orElse("").replace("\r\n", "\n");
        if (!text.startsWith("---\n")) {
            problems.add(fileName + ": front matter is missing (--- title, summary, topic, updated ---)");
            return Optional.empty();
        }
        int end = text.indexOf("\n---", 3);
        if (end < 0) {
            problems.add(fileName + ": front matter is not closed with ---");
            return Optional.empty();
        }
        RawFrontMatter front;
        try {
            front = YAML.readValue(text.substring(4, end + 1), RawFrontMatter.class);
        } catch (Exception e) {
            problems.add(fileName + ": front matter cannot be read: " + firstLine(e));
            return Optional.empty();
        }
        String body = text.substring(Math.min(text.length(), end + 4)).strip();

        int before = problems.size();
        if (blank(front.title())) {
            problems.add(fileName + ": title is missing");
        }
        if (blank(front.summary())) {
            problems.add(fileName + ": summary is missing");
        } else if (front.summary().strip().contains("\n")) {
            problems.add(fileName + ": summary must be one line");
        }
        Topic topic = topic(front.topic(), fileName, problems);
        LocalDate updated = null;
        try {
            updated = LocalDate.parse(front.updated());
        } catch (DateTimeParseException | NullPointerException e) {
            problems.add(fileName + ": updated must be a date like 2026-09-17");
        }
        Set<ConversationChannel> channels = channels(front.channels(), fileName, problems);
        if (body.isEmpty()) {
            problems.add(fileName + ": the article has no text");
        } else if (body.length() > limits.articleMaxChars()) {
            problems.add(fileName + ": the article has " + body.length() + " characters, the limit is "
                    + limits.articleMaxChars());
        }
        if (problems.size() > before) {
            return Optional.empty();
        }
        return Optional
                .of(new Article(id, front.title().strip(), front.summary().strip(), topic, updated, body, channels));
    }

    private static Set<ConversationChannel> channels(List<String> values, String where, List<String> problems) {
        Set<ConversationChannel> channels = new HashSet<>();
        for (String value : values == null ? List.<String> of() : values) {
            try {
                channels.add(ConversationChannel.valueOf(value));
            } catch (IllegalArgumentException | NullPointerException e) {
                problems.add(where + ": channel '" + value + "' is not one of "
                        + List.of(ConversationChannel.values()));
            }
        }
        return channels;
    }

    private static Topic topic(String value, String where, List<String> problems) {
        if (blank(value)) {
            problems.add(where + ": topic is missing");
            return null;
        }
        try {
            return Topic.valueOf(value);
        } catch (IllegalArgumentException e) {
            problems.add(where + ": topic '" + value + "' is not one of " + List.of(Topic.values()));
            return null;
        }
    }

    private static void checkIndex(String name, String index, int maxTokens, List<String> problems) {
        int tokens = KnowledgeIndex.estimateTokens(index);
        if (tokens > maxTokens) {
            problems.add(name + " takes about " + tokens + " tokens, the limit is " + maxTokens);
        }
    }

    private static boolean validId(String id) {
        return id != null && ID.matcher(id).matches();
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private static String firstLine(Exception e) {
        String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        return message.lines().findFirst().orElse(message);
    }
}
