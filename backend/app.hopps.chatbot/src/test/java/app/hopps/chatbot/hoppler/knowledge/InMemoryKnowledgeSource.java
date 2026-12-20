package app.hopps.chatbot.hoppler.knowledge;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Knowledge files held in a map, for tests. */
class InMemoryKnowledgeSource implements KnowledgeSource {

    private final Map<String, String> files = new LinkedHashMap<>();

    static InMemoryKnowledgeSource with(String faq) {
        return new InMemoryKnowledgeSource().file(KnowledgeLoader.FAQ_FILE, faq);
    }

    InMemoryKnowledgeSource file(String name, String content) {
        files.put(name, content);
        return this;
    }

    @Override
    public List<String> fileNames() {
        return List.copyOf(files.keySet());
    }

    @Override
    public Optional<String> read(String fileName) {
        return Optional.ofNullable(files.get(fileName));
    }
}
