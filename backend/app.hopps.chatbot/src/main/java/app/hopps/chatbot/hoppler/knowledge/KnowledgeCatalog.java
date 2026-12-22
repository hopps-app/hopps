package app.hopps.chatbot.hoppler.knowledge;

import app.hopps.chatbot.hoppler.shared.config.HopplerConfig;
import app.hopps.chatbot.hoppler.shared.domain.ConversationChannel;
import app.hopps.chatbot.hoppler.shared.domain.Topic;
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
 * The FAQ and the knowledge articles, loaded once at startup. A broken file stops the start, so a mistake in the texts
 * never goes live unnoticed. FAQ entries can be limited to one channel; every lookup takes the channel, so an entry for
 * the website is never offered in the app.
 */
@Startup
@ApplicationScoped
public class KnowledgeCatalog {

    private static final Logger LOG = Logger.getLogger(KnowledgeCatalog.class);

    private final HopplerConfig config;

    private Knowledge knowledge;
    private Map<ConversationChannel, KnowledgeIndex> indexes;
    private Map<String, FaqEntry> faqById;
    private Map<String, Article> articleById;

    @Inject
    public KnowledgeCatalog(HopplerConfig config) {
        this.config = config;
    }

    /** A catalog of the given knowledge without reading files, for tests. */
    public static KnowledgeCatalog of(Knowledge knowledge) {
        KnowledgeCatalog catalog = new KnowledgeCatalog(null);
        catalog.init(knowledge);
        return catalog;
    }

    @PostConstruct
    void load() {
        init(new KnowledgeLoader(new ClasspathKnowledgeSource(), KnowledgeLoader.Limits.from(config.knowledge()))
                .load());
        LOG.infof("Hoppler knowledge loaded: %d FAQ entries, %d articles", knowledge.faq().size(),
                knowledge.articles().size());
    }

    private void init(Knowledge loaded) {
        this.knowledge = loaded;
        this.indexes = new EnumMap<>(ConversationChannel.class);
        Arrays.stream(ConversationChannel.values())
                .forEach(channel -> indexes.put(channel, KnowledgeIndex.of(loaded, channel)));
        this.faqById = loaded.faq().stream().collect(Collectors.toUnmodifiableMap(FaqEntry::id, Function.identity()));
        this.articleById = loaded.articles()
                .stream()
                .collect(Collectors.toUnmodifiableMap(Article::id, Function.identity()));
    }

    /** The lists the intent router reads in the given channel. */
    public KnowledgeIndex index(ConversationChannel channel) {
        return indexes.get(channel);
    }

    /** The FAQ entry, or empty when it does not exist or is not offered in the channel. */
    public Optional<FaqEntry> faq(String id, ConversationChannel channel) {
        return Optional.ofNullable(id).map(faqById::get).filter(entry -> entry.visibleIn(channel));
    }

    /** The article, or empty when it does not exist or is not offered in the channel. */
    public Optional<Article> article(String id, ConversationChannel channel) {
        return Optional.ofNullable(id).map(articleById::get).filter(article -> article.visibleIn(channel));
    }

    public List<FaqEntry> faqOfTopic(Topic topic, ConversationChannel channel) {
        return knowledge.faqFor(channel).stream().filter(entry -> entry.topic() == topic).toList();
    }

    public List<FaqEntry> allFaq() {
        return knowledge.faq();
    }

    public List<Article> articlesFor(ConversationChannel channel) {
        return knowledge.articlesFor(channel);
    }
}
