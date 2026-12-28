package app.hopps.chatbot.hoppler.knowledge;

import app.hopps.chatbot.hoppler.shared.config.HopplerConfig;
import app.hopps.chatbot.hoppler.shared.domain.ConversationChannel;
import app.hopps.chatbot.hoppler.shared.domain.Topic;
import app.hopps.chatbot.hoppler.faq.service.DatabaseFaqSource;
import app.hopps.chatbot.hoppler.faq.service.FaqImporter;
import io.quarkus.runtime.Startup;
import jakarta.annotation.PostConstruct;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The FAQ and the knowledge articles. The articles are files, read at startup: a broken file stops the start, so a
 * mistake in the texts never goes live unnoticed. The FAQ is in the database and is read again after every change. FAQ
 * entries can be limited to one channel; every lookup takes the channel, so an entry for the website is never offered
 * in the app.
 */
@Startup
@ApplicationScoped
public class KnowledgeCatalog {

    private static final Logger LOG = Logger.getLogger(KnowledgeCatalog.class);

    /** Everything a lookup needs, swapped as one piece when the FAQ changes. */
    private record Snapshot(Knowledge knowledge, Map<ConversationChannel, KnowledgeIndex> indexes,
            Map<String, FaqEntry> faqById, Map<String, Article> articleById) {

        static Snapshot of(Knowledge loaded) {
            Map<ConversationChannel, KnowledgeIndex> indexes = new EnumMap<>(ConversationChannel.class);
            Arrays.stream(ConversationChannel.values())
                    .forEach(channel -> indexes.put(channel, KnowledgeIndex.of(loaded, channel)));
            return new Snapshot(loaded, indexes,
                    loaded.faq().stream().collect(Collectors.toUnmodifiableMap(FaqEntry::id, Function.identity())),
                    loaded.articles()
                            .stream()
                            .collect(Collectors.toUnmodifiableMap(Article::id, Function.identity())));
        }
    }

    private final HopplerConfig config;
    private final FaqImporter importer;
    private final DatabaseFaqSource faqSource;

    private volatile Snapshot snapshot;
    private volatile String faqVersion = "";

    @Inject
    public KnowledgeCatalog(HopplerConfig config, FaqImporter importer, DatabaseFaqSource faqSource) {
        this.config = config;
        this.importer = importer;
        this.faqSource = faqSource;
    }

    /** A catalog of the given knowledge without reading files or the database, for tests. */
    public static KnowledgeCatalog of(Knowledge knowledge) {
        KnowledgeCatalog catalog = new KnowledgeCatalog(null, null, null);
        catalog.snapshot = Snapshot.of(knowledge);
        return catalog;
    }

    /** The first load: the FAQ of faq.yaml is taken over (ids that are missing only), then everything is read. */
    @PostConstruct
    void load() {
        importer.importMissing(loader());
        refresh();
        LOG.infof("Hoppler knowledge loaded: %d FAQ entries, %d articles", snapshot.knowledge().faq().size(),
                snapshot.knowledge().articles().size());
    }

    /** Reads the FAQ from the database again. Called after every change and when another instance changed it. */
    public void refresh() {
        faqVersion = faqSource.version();
        snapshot = Snapshot.of(loader().loadWith(faqSource.activeEntries()));
    }

    /** Whether the FAQ in the database changed since the last load. */
    public boolean faqChanged() {
        return !faqSource.version().equals(faqVersion);
    }

    /** The checker for what the team saves: the same budget as at startup. */
    public KnowledgeLoader loader() {
        return new KnowledgeLoader(new ClasspathKnowledgeSource(), KnowledgeLoader.Limits.from(config.knowledge()));
    }

    /** The articles and the FAQ as they are served now. */
    public Knowledge current() {
        return snapshot.knowledge();
    }

    /** The lists the intent router reads in the given channel. */
    public KnowledgeIndex index(ConversationChannel channel) {
        return snapshot.indexes().get(channel);
    }

    /** The FAQ entry, or empty when it does not exist or is not offered in the channel. */
    public Optional<FaqEntry> faq(String id, ConversationChannel channel) {
        return Optional.ofNullable(id).map(snapshot.faqById()::get).filter(entry -> entry.visibleIn(channel));
    }

    /** The article, or empty when it does not exist or is not offered in the channel. */
    public Optional<Article> article(String id, ConversationChannel channel) {
        return Optional.ofNullable(id).map(snapshot.articleById()::get).filter(article -> article.visibleIn(channel));
    }

    public List<FaqEntry> faqOfTopic(Topic topic, ConversationChannel channel) {
        return snapshot.knowledge().faqFor(channel).stream().filter(entry -> entry.topic() == topic).toList();
    }

    public List<FaqEntry> allFaq() {
        return snapshot.knowledge().faq();
    }

    public List<Article> articlesFor(ConversationChannel channel) {
        return snapshot.knowledge().articlesFor(channel);
    }
}
