package app.hopps.chatbot.hoppler.knowledge;

import java.util.List;

/** The knowledge files are broken. Thrown at startup, so a bad file never reaches a visitor. */
public class KnowledgeException extends IllegalStateException {

    private final List<String> problems;

    public KnowledgeException(List<String> problems) {
        super("Hoppler knowledge is invalid:\n- " + String.join("\n- ", problems));
        this.problems = List.copyOf(problems);
    }

    public List<String> problems() {
        return problems;
    }
}
