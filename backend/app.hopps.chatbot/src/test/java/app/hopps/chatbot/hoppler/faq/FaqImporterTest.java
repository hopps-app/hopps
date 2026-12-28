package app.hopps.chatbot.hoppler.faq;

import app.hopps.chatbot.hoppler.faq.repository.StoredFaqRepository;
import app.hopps.chatbot.hoppler.faq.service.FaqImporter;
import app.hopps.chatbot.hoppler.faq.service.FaqService;
import app.hopps.chatbot.hoppler.knowledge.FaqEntry;
import app.hopps.chatbot.hoppler.knowledge.KnowledgeCatalog;
import app.hopps.chatbot.hoppler.shared.domain.ConversationChannel;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** faq.yaml is the starting set: it adds what is missing and never overwrites what the team did. */
@QuarkusTest
class FaqImporterTest {

    private static final String ID = "was-ist-hopps";

    @Inject
    FaqImporter importer;

    @Inject
    FaqService faq;

    @Inject
    KnowledgeCatalog catalog;

    @Inject
    StoredFaqRepository entries;

    @Test
    void anotherImportAddsNothing() {
        assertEquals(0, importer.importMissing(catalog.loader()));
    }

    @Test
    void aChangeOfTheTeamSurvivesTheNextImport() {
        var original = entries.findById(ID).toEntry();
        var changed = new FaqEntry(ID, original.topic(), original.question(), original.variants(),
                Map.of("de", "Vom Team geändert."), original.channels());
        faq.update(ID, changed, "team@hopps.app");
        try {
            importer.importMissing(catalog.loader());

            assertEquals("Vom Team geändert.",
                    catalog.faq(ID, ConversationChannel.APP).orElseThrow().answerIn("de").orElseThrow());
        } finally {
            faq.update(ID, original, "team@hopps.app");
        }
    }

    @Test
    void aWithdrawnEntryStaysWithdrawn() {
        faq.withdraw(ID, "team@hopps.app");
        try {
            assertEquals(0, importer.importMissing(catalog.loader()));

            assertFalse(catalog.faq(ID, ConversationChannel.APP).isPresent());
        } finally {
            faq.restore(ID, "team@hopps.app");
        }
        assertTrue(catalog.faq(ID, ConversationChannel.APP).isPresent());
    }

    @Test
    void anEntryTheDatabaseLacksComesBack() {
        QuarkusTransaction.requiringNew().run(() -> {
            entries.getEntityManager()
                    .createNativeQuery("delete from faq_entry_change where entry_id = ?1")
                    .setParameter(1, "was-kann-hoppler")
                    .executeUpdate();
            entries.deleteById("was-kann-hoppler");
        });

        assertEquals(1, importer.importMissing(catalog.loader()));
        catalog.refresh();
        assertTrue(catalog.faq("was-kann-hoppler", ConversationChannel.APP).isPresent());
    }
}
