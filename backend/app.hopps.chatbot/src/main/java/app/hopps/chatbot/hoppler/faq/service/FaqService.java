package app.hopps.chatbot.hoppler.faq.service;

import app.hopps.chatbot.hoppler.faq.domain.FaqAction;
import app.hopps.chatbot.hoppler.faq.domain.FaqChange;
import app.hopps.chatbot.hoppler.faq.domain.StoredFaq;
import app.hopps.chatbot.hoppler.faq.repository.FaqChangeRepository;
import app.hopps.chatbot.hoppler.faq.repository.StoredFaqRepository;
import app.hopps.chatbot.hoppler.knowledge.ContentRules;
import app.hopps.chatbot.hoppler.knowledge.FaqEntry;
import app.hopps.chatbot.hoppler.knowledge.Knowledge;
import app.hopps.chatbot.hoppler.knowledge.KnowledgeCatalog;
import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.enterprise.context.ApplicationScoped;
import org.jboss.logging.Logger;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Creates, changes and withdraws FAQ entries. Every change is checked (fields, nothing internal, token budget of the
 * router's list), written to the history with the person who made it, and the chat reads the new FAQ right after.
 */
@ApplicationScoped
public class FaqService {

    private static final Logger LOG = Logger.getLogger(FaqService.class);
    private static final Pattern ID = Pattern.compile("[a-z0-9]+(-[a-z0-9]+)*");

    private final StoredFaqRepository entries;
    private final FaqChangeRepository changes;
    private final FaqSnapshots snapshots;
    private final KnowledgeCatalog catalog;
    private final FaqEmbeddings embeddings;
    private final Clock clock = Clock.systemUTC();

    public FaqService(StoredFaqRepository entries, FaqChangeRepository changes, FaqSnapshots snapshots,
            KnowledgeCatalog catalog, FaqEmbeddings embeddings) {
        this.embeddings = embeddings;
        this.entries = entries;
        this.changes = changes;
        this.snapshots = snapshots;
        this.catalog = catalog;
    }

    public StoredFaq create(FaqEntry entry, String by) {
        return committed(() -> createIn(entry, by));
    }

    private StoredFaq createIn(FaqEntry entry, String by) {
        if (entries.findById(entry.id()) != null) {
            throw new FaqInvalidException(List.of("An entry with the id '" + entry.id() + "' exists already"));
        }
        check(entry);
        var now = clock.instant();
        var stored = new StoredFaq(entry, now, by);
        entries.persist(stored);
        changes.persist(new FaqChange(entry.id(), FaqAction.CREATE, by, now, null, snapshots.of(entry)));
        return afterChange(stored, by, FaqAction.CREATE);
    }

    public StoredFaq update(String id, FaqEntry entry, String by) {
        return committed(() -> updateIn(id, entry, by));
    }

    private StoredFaq updateIn(String id, FaqEntry entry, String by) {
        var stored = require(id);
        var withId = new FaqEntry(id, entry.topic(), entry.question(), entry.variants(), entry.answer(),
                entry.channels());
        check(withId);
        var before = snapshots.of(stored.toEntry());
        var now = clock.instant();
        stored.apply(withId, now, by);
        changes.persist(new FaqChange(id, FaqAction.UPDATE, by, now, before, snapshots.of(withId)));
        return afterChange(stored, by, FaqAction.UPDATE);
    }

    /** Switches the entry off. It stays for the history and can be restored. */
    public StoredFaq withdraw(String id, String by) {
        return committed(() -> withdrawIn(id, by));
    }

    private StoredFaq withdrawIn(String id, String by) {
        var stored = require(id);
        var now = clock.instant();
        stored.setActive(false, now, by);
        var state = snapshots.of(stored.toEntry());
        changes.persist(new FaqChange(id, FaqAction.WITHDRAW, by, now, state, state));
        return afterChange(stored, by, FaqAction.WITHDRAW);
    }

    public StoredFaq restore(String id, String by) {
        return committed(() -> restoreIn(id, by));
    }

    private StoredFaq restoreIn(String id, String by) {
        var stored = require(id);
        check(stored.toEntry());
        var now = clock.instant();
        stored.setActive(true, now, by);
        var state = snapshots.of(stored.toEntry());
        changes.persist(new FaqChange(id, FaqAction.RESTORE, by, now, state, state));
        return afterChange(stored, by, FaqAction.RESTORE);
    }

    /** Runs the change in its own transaction and lets the chat read the FAQ again once it is committed. */
    private StoredFaq committed(java.util.function.Supplier<StoredFaq> change) {
        StoredFaq stored = QuarkusTransaction.requiringNew().call(change::get);
        catalog.refresh();
        return stored;
    }

    /** All entries, withdrawn ones included, by id. */
    public List<StoredFaq> list() {
        return entries.listAll(io.quarkus.panache.common.Sort.by("id"));
    }

    public List<FaqChange> history(String id) {
        require(id);
        return changes.listByEntry(id);
    }

    private StoredFaq require(String id) {
        var stored = entries.findById(id);
        if (stored == null) {
            throw new FaqNotFoundException(id);
        }
        return stored;
    }

    private StoredFaq afterChange(StoredFaq stored, String by, FaqAction action) {
        entries.flush();
        if (action == FaqAction.CREATE || action == FaqAction.UPDATE) {
            embeddings.store(stored.toEntry());
        }
        LOG.infof("FAQ entry %s: %s by %s", stored.getId(), action, by);
        return stored;
    }

    /** The fields, the content and the router's budget. */
    private void check(FaqEntry entry) {
        List<String> problems = new ArrayList<>();
        if (entry.id() == null || !ID.matcher(entry.id()).matches()) {
            problems.add("The id must be lower case words joined by hyphens");
        }
        if (blank(entry.question())) {
            problems.add("The question is missing");
        }
        if (blank(entry.answer().get("de"))) {
            problems.add("The German answer is required");
        }
        if (entry.answer().containsKey("en") && blank(entry.answer().get("en"))) {
            problems.add("The English answer is empty");
        }
        if (entry.variants().stream().anyMatch(FaqService::blank)) {
            problems.add("A variant is empty");
        }
        Stream.concat(Stream.of(entry.question()), Stream.concat(entry.variants().stream(),
                entry.answer().values().stream()))
                .flatMap(text -> ContentRules.internalContent(text).stream())
                .distinct()
                .forEach(found -> problems.add("Nothing internal may be in an entry: '" + found + "'"));
        if (problems.isEmpty()) {
            problems.addAll(budget(entry));
        }
        if (!problems.isEmpty()) {
            throw new FaqInvalidException(problems);
        }
    }

    /** The list of the router with this entry in place of its old version. */
    private List<String> budget(FaqEntry entry) {
        Knowledge current = catalog.current();
        List<FaqEntry> faq = Stream.concat(current.faq().stream().filter(e -> !e.id().equals(entry.id())),
                Stream.of(entry)).toList();
        return catalog.loader().budgetProblems(new Knowledge(faq, current.articles()));
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
