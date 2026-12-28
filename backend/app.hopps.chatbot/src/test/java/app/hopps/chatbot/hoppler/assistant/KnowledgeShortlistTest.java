package app.hopps.chatbot.hoppler.assistant;

import app.hopps.chatbot.hoppler.faq.service.FaqEmbeddings;
import app.hopps.chatbot.hoppler.knowledge.KnowledgeCatalog;
import app.hopps.chatbot.hoppler.knowledge.KnowledgeIndex;
import app.hopps.chatbot.hoppler.shared.domain.ConversationChannel;
import app.hopps.chatbot.hoppler.shared.embedding.EmbeddingService;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** The shortlist of the router: the right entry has to be among the closest ones. Needs the embedding model. */
@QuarkusTest
class KnowledgeShortlistTest {

    /** Questions the way people ask them, in other words than the FAQ uses, and the entry that answers them. */
    private static final Map<String, String> QUESTIONS = new LinkedHashMap<>();
    /** Questions another entry answers just as well. */
    private static final Map<String, String> ALSO_RIGHT = new LinkedHashMap<>();

    static {
        QUESTIONS.put("Muss ich für hopps bezahlen?", "kosten");
        QUESTIONS.put("Ist das Programm umsonst für kleine Vereine?", "kosten");
        QUESTIONS.put("Wer hat hopps entwickelt?", "wer-steht-hinter-hopps");
        QUESTIONS.put("Kann man den Quellcode einsehen?", "open-source");
        QUESTIONS.put("Funktioniert das auch für einen Verein in Zürich?", "schweiz");
        QUESTIONS.put("Gibt es hopps auch auf Englisch?", "sprachen");
        QUESTIONS.put("Wie schreibe ich dem Support?", "team-erreichen");
        QUESTIONS.put("Wofür brauche ich Bommel?", "was-ist-ein-bommel");
        QUESTIONS.put("Ich betreue den Sportverein und den Förderverein, geht das in einem Konto?", "mehrere-vereine");
        QUESTIONS.put("Kann ich Belege mit dem Smartphone fotografieren und hochladen?", "handy-app");
        QUESTIONS.put("Welche Daten holt sich die KI aus der Rechnung?", "ki-auslesung");
        QUESTIONS.put("Ich will nicht, dass eine KI meine Belege liest", "ki-abschalten");
        QUESTIONS.put("Versteht hopps XRechnung und ZUGFeRD?", "e-rechnung");
        QUESTIONS.put("Eine Rechnung betrifft zwei Abteilungen, kann ich sie teilen?", "beleg-aufteilen");
        QUESTIONS.put("Mein Kassenwart soll Belege einreichen, hat aber keinen Zugang", "upload-link");
        QUESTIONS.put("Ich habe aus Versehen einen Beleg gelöscht", "beleg-wiederherstellen");
        QUESTIONS.put("Erkennt hopps meine Sparkasse beim Import?", "erkannte-banken");
        QUESTIONS.put("Ich habe die CSV zweimal hochgeladen, sind die Buchungen jetzt doppelt?",
                "auszug-doppelt-importieren");
        QUESTIONS.put("Wie führe ich die Handkasse vom Sommerfest?", "barkasse");
        QUESTIONS.put("Ideeller Bereich und Zweckbetrieb trennen", "steuerliche-sphaeren");
        QUESTIONS.put("Kann ich eine Excel-Tabelle meiner Buchungen herunterladen?", "datenexport");
        QUESTIONS.put("Ich brauche eine Einnahmen-Überschuss-Rechnung für das Finanzamt", "eur");
        QUESTIONS.put("Können Mitglieder eine Bescheinigung für ihre Spende bekommen?", "spendenquittungen");
        QUESTIONS.put("Entspricht die Aufbewahrung den Vorgaben der Finanzverwaltung?", "gobd");
        ALSO_RIGHT.put("Entspricht die Aufbewahrung den Vorgaben der Finanzverwaltung?", "aufbewahrung");
        QUESTIONS.put("Darf der Schriftführer Buchungen sehen aber nicht ändern?", "rollen");
        QUESTIONS.put("Wer sieht meine Daten, wenn ich Hilfe brauche?", "support-zugriff");
        QUESTIONS.put("In welchem Rechenzentrum liegen die Belege?", "daten-speicherort");
        QUESTIONS.put("Ich möchte hopps auf unserem eigenen Server installieren", "selbst-betreiben");
        QUESTIONS.put("Können wir uns mit dem Konto unseres Verbands anmelden?", "sso");
        QUESTIONS.put("Wie lange muss ich Rechnungen aufheben?", "aufbewahrung");
    }

    @Inject
    KnowledgeShortlist shortlist;

    @Inject
    KnowledgeCatalog catalog;

    @Inject
    app.hopps.chatbot.hoppler.faq.service.FaqSimilarity similarity;

    @Inject
    EmbeddingService embeddings;

    @Inject
    FaqEmbeddings faqEmbeddings;

    @BeforeEach
    void modelAndVectors() {
        assumeTrue(embeddings.available(), "run scripts/download-embedding-model.sh");
        faqEmbeddings.fillMissing();
    }

    private boolean lists(KnowledgeIndex index, String faqId) {
        return index.labelOf(faqId).map(label -> index.faq().contains(label + ":")).orElse(false);
    }

    private double recall(int faqCount) {
        long found = QUESTIONS.entrySet().stream().filter(e -> {
            var index = shortlist.index(ConversationChannel.APP, e.getKey(), faqCount);
            boolean listed = lists(index, e.getValue())
                    || (ALSO_RIGHT.containsKey(e.getKey()) && lists(index, ALSO_RIGHT.get(e.getKey())));
            if (!listed) {
                var ranking = new java.util.ArrayList<>(similarity.ranking(e.getKey()).entrySet());
                int rank = 1 + (int) ranking.stream().takeWhile(r -> !r.getKey().equals(e.getValue())).count();
                System.out.printf("Missed at top %d: %s -> %s (rank %d, score %.2f, best %s %.2f)%n", faqCount,
                        e.getKey(), e.getValue(), rank, ranking.get(rank - 1).getValue(), ranking.get(0).getKey(),
                        ranking.get(0).getValue());
            }
            return listed;
        }).count();
        return (double) found / QUESTIONS.size();
    }

    @Test
    void theRightEntryIsAmongTheClosest() {
        double at10 = recall(10);
        double at15 = recall(15);
        System.out.printf("Shortlist recall over %d questions: top 10 = %.2f, top 15 = %.2f%n", QUESTIONS.size(), at10,
                at15);
        assertTrue(at15 >= 0.9, "recall at 15 was " + at15);
        assertTrue(at15 >= at10);
    }

    @Test
    void theListIsShorterThanTheFullOne() {
        KnowledgeIndex full = catalog.index(ConversationChannel.APP);
        KnowledgeIndex short10 = shortlist.index(ConversationChannel.APP, "Was kostet hopps?", 10);

        assertTrue(short10.faq().lines().count() <= 10);
        assertTrue(short10.faq().length() < full.faq().length());
        assertEquals(full.articles(), short10.articles());
        assertTrue(lists(short10, "kosten"));
    }

    @Test
    void anEntryKeepsItsLabelAndOnlyListedEntriesCanBeChosen() {
        KnowledgeIndex full = catalog.index(ConversationChannel.APP);
        KnowledgeIndex shortList = shortlist.index(ConversationChannel.APP, "Was kostet hopps?", 5);

        assertEquals(full.labelOf("kosten"), shortList.labelOf("kosten"));
        String hidden = full.faqIds().stream().filter(id -> !lists(shortList, id)).findFirst().orElseThrow();
        assertTrue(shortList.faqIdOf(full.labelOf("kosten").orElseThrow()).isPresent());
        assertFalse(shortList.faqIdOf(full.labelOf(hidden).orElseThrow()).isPresent());
    }

    @Test
    void aBlankQuestionGetsTheFullLists() {
        assertEquals(catalog.index(ConversationChannel.APP), shortlist.index(ConversationChannel.APP, " ", 5));
    }
}
