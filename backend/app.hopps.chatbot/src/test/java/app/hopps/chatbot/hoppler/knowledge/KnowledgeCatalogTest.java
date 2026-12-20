package app.hopps.chatbot.hoppler.knowledge;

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
        assertNotNull(catalog.index());
        assertTrue(catalog.faq("gibt-es-nicht").isEmpty());
        assertTrue(catalog.faq(null).isEmpty());
        assertTrue(catalog.article("gibt-es-nicht").isEmpty());
        assertNotNull(catalog.faqOfTopic(Topic.OTHER));
    }

    @Test
    void classpathSourceListsTheFaqFile() {
        ClasspathKnowledgeSource source = new ClasspathKnowledgeSource();

        assertTrue(source.fileNames().contains("faq.yaml"));
        assertTrue(source.read("faq.yaml").isPresent());
        assertTrue(source.read("nicht-da.md").isEmpty());
    }
}
