package app.hopps.chatbot.hoppler.knowledge;

import java.util.List;
import java.util.Optional;

/** Where the knowledge files come from: the classpath in the service, a map in tests. */
public interface KnowledgeSource {

    /** File names directly inside the knowledge folder, e.g. {@code faq.yaml} and {@code kategorien.md}. */
    List<String> fileNames();

    Optional<String> read(String fileName);
}
