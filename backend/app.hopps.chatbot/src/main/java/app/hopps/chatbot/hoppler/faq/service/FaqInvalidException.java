package app.hopps.chatbot.hoppler.faq.service;

import jakarta.ws.rs.BadRequestException;

import java.util.List;

/** The entry breaks a rule. The problems are meant to be shown to the team. */
public class FaqInvalidException extends BadRequestException {

    private final transient List<String> problems;

    public FaqInvalidException(List<String> problems) {
        super(String.join("; ", problems));
        this.problems = List.copyOf(problems);
    }

    public List<String> problems() {
        return problems;
    }
}
