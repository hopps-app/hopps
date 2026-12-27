package app.hopps.chatbot.hoppler.knowledge;

import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import org.jboss.logging.Logger;

/** Reads the FAQ again when another instance of the service changed it. */
@ApplicationScoped
public class KnowledgeRefresh {

    private static final Logger LOG = Logger.getLogger(KnowledgeRefresh.class);

    private final KnowledgeCatalog catalog;

    public KnowledgeRefresh(KnowledgeCatalog catalog) {
        this.catalog = catalog;
    }

    @Scheduled(every = "30s", concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void refreshIfChanged() {
        try {
            if (catalog.faqChanged()) {
                catalog.refresh();
                LOG.info("The FAQ changed, read again");
            }
        } catch (RuntimeException e) {
            LOG.warn("The FAQ could not be read again, the old one stays", e);
        }
    }
}
