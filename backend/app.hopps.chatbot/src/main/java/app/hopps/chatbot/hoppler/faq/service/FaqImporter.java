package app.hopps.chatbot.hoppler.faq.service;

import app.hopps.chatbot.hoppler.faq.domain.FaqAction;
import app.hopps.chatbot.hoppler.faq.domain.FaqChange;
import app.hopps.chatbot.hoppler.faq.domain.StoredFaq;
import app.hopps.chatbot.hoppler.faq.repository.FaqChangeRepository;
import app.hopps.chatbot.hoppler.faq.repository.StoredFaqRepository;
import app.hopps.chatbot.hoppler.knowledge.FaqEntry;
import app.hopps.chatbot.hoppler.knowledge.KnowledgeLoader;
import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.enterprise.context.ApplicationScoped;
import org.jboss.logging.Logger;

import java.time.Clock;
import java.util.List;
import java.util.Set;

/**
 * Takes over the FAQ of {@code faq.yaml} as the starting set. Only ids the database does not know yet are added, so
 * what the team changed or withdrew is never overwritten, and a new release can bring new entries.
 */
@ApplicationScoped
public class FaqImporter {

    static final String BY = "faq.yaml";
    private static final Logger LOG = Logger.getLogger(FaqImporter.class);

    private final StoredFaqRepository entries;
    private final FaqChangeRepository changes;
    private final FaqSnapshots snapshots;
    private final Clock clock = Clock.systemUTC();

    public FaqImporter(StoredFaqRepository entries, FaqChangeRepository changes, FaqSnapshots snapshots) {
        this.entries = entries;
        this.changes = changes;
        this.snapshots = snapshots;
    }

    /** @return how many entries were added */
    public int importMissing(KnowledgeLoader loader) {
        List<FaqEntry> fromFile = loader.load().faq();
        int added = QuarkusTransaction.requiringNew().call(() -> add(fromFile));
        if (added > 0) {
            LOG.infof("%d FAQ entries taken over from faq.yaml", added);
        }
        return added;
    }

    private int add(List<FaqEntry> fromFile) {
        Set<String> known = entries.allIds();
        var now = clock.instant();
        int added = 0;
        for (FaqEntry entry : fromFile) {
            if (known.contains(entry.id())) {
                continue;
            }
            entries.persist(new StoredFaq(entry, now, BY));
            changes.persist(new FaqChange(entry.id(), FaqAction.IMPORT, BY, now, null, snapshots.of(entry)));
            added++;
        }
        return added;
    }
}
