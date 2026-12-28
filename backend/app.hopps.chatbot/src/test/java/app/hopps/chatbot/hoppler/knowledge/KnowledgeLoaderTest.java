package app.hopps.chatbot.hoppler.knowledge;

import java.util.List;
import app.hopps.chatbot.hoppler.shared.domain.ConversationChannel;
import app.hopps.chatbot.hoppler.shared.domain.Topic;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KnowledgeLoaderTest {

    private static final KnowledgeLoader.Limits LIMITS = new KnowledgeLoader.Limits(400, 200, 100);

    private static final String FAQ = """
            - id: kategoriegruppen
              topic: CATEGORIES
              question: Was sind Kategoriegruppen?
              variants:
                - Wofür gibt es Kategoriegruppen?
              answer:
                de: |
                  Kategoriegruppen fassen Kategorien zusammen.
                en: |
                  Category groups bundle categories.
            """;

    private static final String ARTICLE = """
            ---
            title: Kategorien
            summary: Wie Kategorien Transaktionen ordnen.
            topic: CATEGORIES
            updated: 2026-09-17
            ---
            Kategorien ordnen Transaktionen.
            """;

    private static Knowledge load(KnowledgeSource source) {
        return new KnowledgeLoader(source, LIMITS).load();
    }

    private static void assertProblem(KnowledgeSource source, String expected) {
        KnowledgeException e = assertThrows(KnowledgeException.class, () -> load(source));
        assertTrue(e.problems().stream().anyMatch(problem -> problem.contains(expected)),
                "expected a problem containing '" + expected + "' but got " + e.problems());
    }

    private static InMemoryKnowledgeSource emptyFaqWith(String name, String content) {
        return InMemoryKnowledgeSource.with("[]").file(name, content);
    }

    @Test
    void loadsFaqAndArticles() {
        Knowledge knowledge = load(InMemoryKnowledgeSource.with(FAQ).file("kategorien.md", ARTICLE));

        assertEquals(1, knowledge.faq().size());
        FaqEntry entry = knowledge.faq().get(0);
        assertEquals("kategoriegruppen", entry.id());
        assertEquals(Topic.CATEGORIES, entry.topic());
        assertEquals(java.util.List.of("Wofür gibt es Kategoriegruppen?"), entry.variants());
        assertEquals(Optional.of("Kategoriegruppen fassen Kategorien zusammen.\n"), entry.answerIn("de"));
        assertTrue(entry.answerIn("en").isPresent());
        assertTrue(entry.answerIn("uk").isEmpty());

        assertEquals(1, knowledge.articles().size());
        Article article = knowledge.articles().get(0);
        assertEquals("kategorien", article.id());
        assertEquals("Kategorien", article.title());
        assertEquals(Topic.CATEGORIES, article.topic());
        assertEquals("2026-09-17", article.updated().toString());
        assertEquals("Kategorien ordnen Transaktionen.", article.body());
    }

    @Test
    void emptyFaqIsAllowed() {
        assertTrue(load(InMemoryKnowledgeSource.with("[]\n")).faq().isEmpty());
        assertTrue(load(InMemoryKnowledgeSource.with("# only a comment\n")).faq().isEmpty());
    }

    @Test
    void readsArticlesWithWindowsLineEndings() {
        Knowledge knowledge = load(emptyFaqWith("kategorien.md", ARTICLE.replace("\n", "\r\n")));

        assertEquals("Kategorien", knowledge.articles().get(0).title());
    }

    @Test
    void indexHoldsQuestionsAndSummariesButNoAnswersOrBodies() {
        KnowledgeIndex index = KnowledgeIndex
                .of(load(InMemoryKnowledgeSource.with(FAQ).file("kategorien.md", ARTICLE)), ConversationChannel.APP);

        assertEquals("- FAQ01: Was sind Kategoriegruppen? | Wofür gibt es Kategoriegruppen?", index.faq());
        assertEquals("- kategorien: Kategorien. Wie Kategorien Transaktionen ordnen. (CATEGORIES)", index.articles());
        assertFalse((index.faq() + index.articles()).contains("fassen Kategorien zusammen"));
        assertFalse((index.faq() + index.articles()).contains("ordnen Transaktionen."));
    }

    @Test
    void entriesWithoutChannelsAreOfferedEverywhere() {
        Knowledge knowledge = load(InMemoryKnowledgeSource.with(FAQ));

        assertTrue(knowledge.faq().get(0).channels().isEmpty());
        assertEquals(1, knowledge.faqFor(ConversationChannel.APP).size());
        assertEquals(1, knowledge.faqFor(ConversationChannel.WEBSITE).size());
    }

    @Test
    void articlesWithChannelsAreOfferedAndIndexedOnlyThere() {
        Knowledge knowledge = load(InMemoryKnowledgeSource.with(FAQ)
                .file("kategorien.md", ARTICLE.replace("updated: 2026-09-17", "updated: 2026-09-17\nchannels: [APP]")));

        assertEquals(1, knowledge.articlesFor(ConversationChannel.APP).size());
        assertTrue(knowledge.articlesFor(ConversationChannel.WEBSITE).isEmpty());
        assertFalse(KnowledgeIndex.of(knowledge, ConversationChannel.APP).articles().isEmpty());
        assertTrue(KnowledgeIndex.of(knowledge, ConversationChannel.WEBSITE).articles().isEmpty());
    }

    @Test
    void anArticleWithAnUnknownChannelIsRejected() {
        assertProblem(
                emptyFaqWith("kategorien.md",
                        ARTICLE.replace("updated: 2026-09-17", "updated: 2026-09-17\nchannels: [MOBILE]")),
                "channel 'MOBILE'");
    }

    @Test
    void entriesWithChannelsAreOfferedOnlyThere() {
        Knowledge knowledge = load(
                InMemoryKnowledgeSource
                        .with(FAQ.replace("  topic: CATEGORIES", "  topic: CATEGORIES\n  channels: [WEBSITE]")));

        assertEquals(1, knowledge.faqFor(ConversationChannel.WEBSITE).size());
        assertTrue(knowledge.faqFor(ConversationChannel.APP).isEmpty());
        assertEquals("", KnowledgeIndex.of(knowledge, ConversationChannel.APP).faq());
        assertEquals(List.of("kategoriegruppen"), KnowledgeIndex.of(knowledge, ConversationChannel.WEBSITE).faqIds());
    }

    @Test
    void unknownChannelFails() {
        assertProblem(
                InMemoryKnowledgeSource
                        .with(FAQ.replace("  topic: CATEGORIES", "  topic: CATEGORIES\n  channels: [WHATSAPP]")),
                "channel 'WHATSAPP'");
    }

    @Test
    void missingFaqFileFails() {
        assertProblem(new InMemoryKnowledgeSource().file("kategorien.md", ARTICLE), "faq.yaml is missing");
    }

    @Test
    void brokenYamlFails() {
        assertProblem(InMemoryKnowledgeSource.with("- id: [unclosed"), "faq.yaml cannot be read");
    }

    @Test
    void unknownFaqFieldFails() {
        assertProblem(InMemoryKnowledgeSource.with(FAQ + "  qestion: typo\n"), "cannot be read");
    }

    @Test
    void faqNeedsGermanAnswer() {
        assertProblem(InMemoryKnowledgeSource.with(FAQ.replace("de: |", "xx: |")), "answer.de is required");
        assertProblem(InMemoryKnowledgeSource.with(FAQ.replace("de: |", "xx: |")), "answer language 'xx'");
    }

    @Test
    void faqTopicMustBeInTheEnum() {
        assertProblem(InMemoryKnowledgeSource.with(FAQ.replace("CATEGORIES", "KATEGORIEN")), "topic 'KATEGORIEN'");
    }

    @Test
    void faqIdsMustBeValidAndUnique() {
        assertProblem(InMemoryKnowledgeSource.with(FAQ + FAQ), "duplicate id");
        assertProblem(InMemoryKnowledgeSource.with(FAQ.replace("id: kategoriegruppen", "id: Kategorie Gruppen")),
                "id must be lower case");
    }

    @Test
    void articleNeedsFrontMatter() {
        assertProblem(emptyFaqWith("kategorien.md", "Nur Text"), "front matter is missing");
        assertProblem(emptyFaqWith("kategorien.md", "---\ntitle: A\nText"), "not closed");
    }

    @Test
    void articleNeedsTitleSummaryTopicAndDate() {
        assertProblem(emptyFaqWith("a.md", ARTICLE.replace("summary: Wie Kategorien Transaktionen ordnen.\n", "")),
                "summary is missing");
        assertProblem(emptyFaqWith("a.md", ARTICLE.replace("title: Kategorien\n", "")), "title is missing");
        assertProblem(emptyFaqWith("a.md", ARTICLE.replace("topic: CATEGORIES", "topic: NOPE")), "topic 'NOPE'");
        assertProblem(emptyFaqWith("a.md", ARTICLE.replace("2026-09-17", "gestern")), "updated must be a date");
    }

    @Test
    void articleAboveTheSizeLimitFails() {
        assertProblem(emptyFaqWith("a.md", ARTICLE + "x".repeat(400)), "the limit is 400");
    }

    @Test
    void badArticleFileNameFails() {
        assertProblem(emptyFaqWith("Erste Schritte.md", ARTICLE), "the file name must be lower case");
    }

    @Test
    void unknownFileTypeFails() {
        assertProblem(emptyFaqWith("notes.txt", "x"), "unknown file");
    }

    @Test
    void indexAboveItsTokenLimitFails() {
        String longFaq = FAQ.replace("Was sind Kategoriegruppen?", "Was sind Kategoriegruppen? " + "x".repeat(1000));
        assertProblem(InMemoryKnowledgeSource.with(longFaq), "FAQ index for APP takes about");
    }

    @Test
    void reportsAllProblemsAtOnce() {
        InMemoryKnowledgeSource source = InMemoryKnowledgeSource.with(FAQ.replace("CATEGORIES", "NOPE"))
                .file("a.md",
                        "kein front matter");

        assertEquals(2, assertThrows(KnowledgeException.class, () -> load(source)).problems().size());
    }
}
