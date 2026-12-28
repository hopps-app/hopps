package app.hopps.chatbot.hoppler.knowledge;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The knowledge ends up in answers for the public, so nothing internal may be in it: no code paths, branch names, mail
 * addresses or talk about customers.
 */
class KnowledgeLintTest {

    static List<String> violations(KnowledgeSource source) {
        List<String> found = new ArrayList<>();
        for (String name : source.fileNames()) {
            ContentRules.internalContent(source.read(name).orElse(""))
                    .forEach(match -> found.add(name + ": '" + match + "'"));
        }
        return found;
    }

    @Test
    void shippedKnowledgeHasNothingInternal() {
        assertTrue(violations(new ClasspathKnowledgeSource()).isEmpty(),
                () -> "internal content: " + violations(new ClasspathKnowledgeSource()));
    }

    @Test
    void lintFindsInternalPatterns() {
        InMemoryKnowledgeSource source = InMemoryKnowledgeSource.with("[]")
                .file("a.md",
                        "Branch feat/938, Datei Foo.java, Mail team@hopps.app, intern abgestimmt, OneDrive");

        assertEquals(5, violations(source).size());
    }

    @Test
    void lintAcceptsThePublicContactAddressOnly() {
        InMemoryKnowledgeSource source = InMemoryKnowledgeSource.with("[]")
                .file("a.md",
                        "Fragen an info@hopps.app. Nicht an max.mustermann@example.org.");

        assertEquals(1, violations(source).size());
    }

    @Test
    void lintAcceptsNormalHelpText() {
        InMemoryKnowledgeSource source = InMemoryKnowledgeSource.with("[]")
                .file("a.md",
                        "Kategorien ordnen Transaktionen. Wer ein Konto hat, sieht die Auswertung.");

        assertTrue(violations(source).isEmpty());
    }
}
