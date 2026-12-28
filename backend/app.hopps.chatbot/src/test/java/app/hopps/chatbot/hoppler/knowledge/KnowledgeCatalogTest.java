package app.hopps.chatbot.hoppler.knowledge;

import app.hopps.chatbot.hoppler.shared.domain.ConversationChannel;
import app.hopps.chatbot.hoppler.shared.domain.Topic;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The service starts with the knowledge files it ships. */
@QuarkusTest
class KnowledgeCatalogTest {

    @Inject
    KnowledgeCatalog catalog;

    @Test
    void loadsTheShippedKnowledgeAtStartup() {
        assertNotNull(catalog.index(ConversationChannel.APP));
        assertNotNull(catalog.index(ConversationChannel.WEBSITE));
        assertTrue(catalog.faq("gibt-es-nicht", ConversationChannel.APP).isEmpty());
        assertTrue(catalog.faq(null, ConversationChannel.APP).isEmpty());
        assertTrue(catalog.article("gibt-es-nicht", ConversationChannel.APP).isEmpty());
        assertNotNull(catalog.faqOfTopic(Topic.OTHER, ConversationChannel.APP));
    }

    @Test
    void offersEntriesOnlyInTheirChannel() {
        assertTrue(catalog.faq("verein-registrieren", ConversationChannel.WEBSITE).isPresent());
        assertTrue(catalog.faq("verein-registrieren", ConversationChannel.APP).isEmpty());
        assertTrue(catalog.faq("verein-verlassen", ConversationChannel.APP).isPresent());
        assertTrue(catalog.faq("verein-verlassen", ConversationChannel.WEBSITE).isEmpty());
        assertTrue(catalog.faq("was-ist-ein-bommel", ConversationChannel.APP).isPresent());
        assertTrue(catalog.faq("was-ist-ein-bommel", ConversationChannel.WEBSITE).isPresent());
        assertTrue(catalog.index(ConversationChannel.APP).faqIds().contains("was-ist-ein-bommel"));
        assertTrue(!catalog.index(ConversationChannel.APP).faq().contains("verein-registrieren"));
    }

    @Test
    void classpathSourceListsTheFaqFile() {
        ClasspathKnowledgeSource source = new ClasspathKnowledgeSource();

        assertTrue(source.fileNames().contains("faq.yaml"));
        assertTrue(source.read("faq.yaml").isPresent());
        assertTrue(source.read("nicht-da.md").isEmpty());
    }
}
