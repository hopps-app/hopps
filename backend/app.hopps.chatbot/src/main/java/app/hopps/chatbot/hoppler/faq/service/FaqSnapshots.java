package app.hopps.chatbot.hoppler.faq.service;

import app.hopps.chatbot.hoppler.knowledge.FaqEntry;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;

/** An entry as JSON for the history. */
@ApplicationScoped
public class FaqSnapshots {

    private final ObjectMapper mapper;

    public FaqSnapshots(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    public String of(FaqEntry entry) {
        try {
            return mapper.writeValueAsString(entry);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("A FAQ entry cannot be written as JSON", e);
        }
    }
}
