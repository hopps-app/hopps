package app.hopps.chatbot.hoppler.shared.budget;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.jboss.logging.Logger;

import dev.langchain4j.model.chat.ChatModel;
import io.quarkiverse.langchain4j.ModelName;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

/**
 * Whether the language model answers right now. The widget asks before it shows itself, so a model that is down does
 * not leave people with a chat that cannot answer. The result is kept for a minute; a probe never blocks a request for
 * longer than a few seconds, and until the first probe is done the model counts as available.
 */
@ApplicationScoped
public class LlmHealth {

    private static final Logger LOG = Logger.getLogger(LlmHealth.class);
    static final Duration KEEP = Duration.ofSeconds(60);
    private static final long WAIT_MILLIS = 3000;

    private record Probe(CompletableFuture<Boolean> result, long startedAt) {
    }

    private final AtomicReference<Probe> current = new AtomicReference<>();
    private volatile boolean lastKnown = true;

    @Inject
    @ModelName("hoppler")
    ChatModel model;

    public boolean isAvailable() {
        Probe probe = current.get();
        long now = System.nanoTime();
        if (probe == null || now - probe.startedAt() > KEEP.toNanos()) {
            Probe fresh = new Probe(CompletableFuture.supplyAsync(this::ask), now);
            if (current.compareAndSet(probe, fresh)) {
                probe = fresh;
            } else {
                probe = current.get();
            }
        }
        try {
            lastKnown = probe.result().get(WAIT_MILLIS, TimeUnit.MILLISECONDS);
        } catch (Exception e) {
            // The probe is still running: the last known state holds
        }
        return lastKnown;
    }

    private boolean ask() {
        try {
            model.chat("ok");
            return true;
        } catch (RuntimeException e) {
            LOG.debugf("The language model does not answer: %s", e.getMessage());
            return false;
        }
    }
}
