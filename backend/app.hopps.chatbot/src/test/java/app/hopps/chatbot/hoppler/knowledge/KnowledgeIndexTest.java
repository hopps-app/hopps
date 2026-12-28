package app.hopps.chatbot.hoppler.knowledge;

import app.hopps.chatbot.hoppler.shared.domain.ConversationChannel;
import app.hopps.chatbot.hoppler.shared.domain.Topic;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The router names FAQ entries by labels in list order, so a random id never reaches the model. */
class KnowledgeIndexTest {

    private static FaqEntry entry(String id, Set<ConversationChannel> channels) {
        return new FaqEntry(id, Topic.OTHER, "Frage " + id, List.of("Variante " + id), Map.of("de", "Antwort"),
                channels);
    }

    private static KnowledgeIndex index(int entries) {
        List<FaqEntry> faq = IntStream.rangeClosed(1, entries)
                .mapToObj(i -> entry("id-" + i, Set.of()))
                .toList();
        return KnowledgeIndex.of(new Knowledge(faq, List.of()), ConversationChannel.APP);
    }

    @Test
    void theListShowsLabelsInsteadOfIds() {
        var index = index(3);
        assertEquals(
                "- FAQ01: Frage id-1 | Variante id-1\n- FAQ02: Frage id-2 | Variante id-2\n- FAQ03: Frage id-3 | Variante id-3",
                index.faq());
        assertFalse(index.faq().contains("id-1:"));
    }

    @Test
    void aLabelLeadsBackToTheEntry() {
        var index = index(12);
        assertEquals("id-7", index.faqIdOf("FAQ07").orElseThrow());
        assertEquals("FAQ07", index.labelOf("id-7").orElseThrow());
    }

    @Test
    void aLabelIsReadWhateverItsCaseSpacingOrZeros() {
        var index = index(12);
        assertEquals("id-7", index.faqIdOf("faq07").orElseThrow());
        assertEquals("id-7", index.faqIdOf(" FAQ 7 ").orElseThrow());
        assertEquals("id-7", index.faqIdOf("FAQ007").orElseThrow());
    }

    @Test
    void whatIsNoLabelOfTheListFindsNothing() {
        var index = index(12);
        assertTrue(index.faqIdOf("FAQ00").isEmpty());
        assertTrue(index.faqIdOf("FAQ13").isEmpty());
        assertTrue(index.faqIdOf("id-7").isEmpty());
        assertTrue(index.faqIdOf("FAQ99999999999").isEmpty());
        assertTrue(index.faqIdOf(null).isEmpty());
        assertTrue(index.labelOf("unbekannt").isEmpty());
    }

    @Test
    void labelsGetAThirdDigitFromAHundredEntries() {
        var index = index(100);
        assertEquals("FAQ001", index.labelOf("id-1").orElseThrow());
        assertEquals("FAQ100", index.labelOf("id-100").orElseThrow());
        assertEquals("id-100", index.faqIdOf("FAQ100").orElseThrow());
    }

    @Test
    void anEntryOfTheOtherChannelIsNotListed() {
        var knowledge = new Knowledge(List.of(entry("a", Set.of(ConversationChannel.APP)),
                entry("b", Set.of(ConversationChannel.WEBSITE)), entry("c", Set.of())), List.of());
        var app = KnowledgeIndex.of(knowledge, ConversationChannel.APP);
        assertEquals(List.of("a", "c"), app.faqIds());
        assertEquals("c", app.faqIdOf("FAQ02").orElseThrow());
    }
}
