package app.hopps.chatbot.hoppler.knowledge;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The knowledge ends up in answers for the public, so nothing internal may be in it: no code paths, branch names, mail
 * addresses or talk about customers.
 */
class KnowledgeLintTest {

    private static final List<Pattern> INTERNAL = List.of(Pattern.compile("feat/"), Pattern.compile("fix/"),
            Pattern.compile("\\.java\\b"), Pattern.compile("\\.tsx?\\b"), Pattern.compile("\\bsrc/"),
            Pattern.compile("[\\w.+-]+@[\\w-]+\\.[\\w.-]+"), Pattern.compile("OneDrive", Pattern.CASE_INSENSITIVE),
            Pattern.compile("Kundenanfrage", Pattern.CASE_INSENSITIVE),
            Pattern.compile("\\bintern\\w*", Pattern.CASE_INSENSITIVE));

    /** The public contact address may appear in answers, every other address may not. */
    private static final String PUBLIC_CONTACT = "info@hopps.app";

    static List<String> violations(KnowledgeSource source) {
        List<String> found = new ArrayList<>();
        for (String name : source.fileNames()) {
            String text = source.read(name).orElse("").replace(PUBLIC_CONTACT, "");
            for (Pattern pattern : INTERNAL) {
                var matcher = pattern.matcher(text);
                if (matcher.find()) {
                    found.add(name + ": '" + matcher.group() + "'");
                }
            }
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
