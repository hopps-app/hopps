package app.hopps.chatbot.hoppler.knowledge;

import app.hopps.chatbot.hoppler.shared.config.HopplerConfig;
import app.hopps.chatbot.hoppler.shared.domain.Topic;
import io.quarkus.runtime.Startup;
import jakarta.annotation.PostConstruct;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The FAQ and the knowledge articles, loaded once at startup. A broken file stops the start.
 */
@Startup
@ApplicationScoped
public class KnowledgeCatalog {

    private static final Logger LOG = Logger.getLogger(KnowledgeCatalog.class);

    private final HopplerConfig config;

    private Knowledge knowledge;
    private KnowledgeIndex index;
    private Map<String, FaqEntry> faqById;
    private Map<String, Article> articleById;

    @Inject
    public KnowledgeCatalog(HopplerConfig config) {
        this.config = config;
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
        this.index = KnowledgeIndex.of(loaded);
        this.faqById = loaded.faq().stream().collect(Collectors.toUnmodifiableMap(FaqEntry::id, Function.identity()));
        this.articleById = loaded.articles()
                .stream()
                .collect(Collectors.toUnmodifiableMap(Article::id, Function.identity()));
    }

    /** The lists the intent router reads. */
    public KnowledgeIndex index() {
        return index;
    }

    public Optional<FaqEntry> faq(String id) {
        return Optional.ofNullable(id).map(faqById::get);
    }

    public Optional<Article> article(String id) {
        return Optional.ofNullable(id).map(articleById::get);
    }

    public List<FaqEntry> faqOfTopic(Topic topic) {
        return knowledge.faq().stream().filter(entry -> entry.topic() == topic).toList();
    }

    public List<FaqEntry> allFaq() {
        return knowledge.faq();
    }

    public List<Article> allArticles() {
        return knowledge.articles();
    }
}
