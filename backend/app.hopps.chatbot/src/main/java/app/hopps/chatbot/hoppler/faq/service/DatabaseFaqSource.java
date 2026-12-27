package app.hopps.chatbot.hoppler.faq.service;

import app.hopps.chatbot.hoppler.faq.repository.StoredFaqRepository;
import app.hopps.chatbot.hoppler.knowledge.FaqEntry;
import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;

/** The FAQ the chat answers from: the active entries in the database. */
@ApplicationScoped
public class DatabaseFaqSource {

    private final StoredFaqRepository entries;

    public DatabaseFaqSource(StoredFaqRepository entries) {
        this.entries = entries;
    }

    public List<FaqEntry> activeEntries() {
        return QuarkusTransaction.requiringNew()
                .call(() -> entries.listActive().stream().map(stored -> stored.toEntry()).toList());
    }

    /** Changes with every edit, so an instance can tell that another one changed the FAQ. */
    public String version() {
        return QuarkusTransaction.requiringNew().call(entries::version);
    }
}
