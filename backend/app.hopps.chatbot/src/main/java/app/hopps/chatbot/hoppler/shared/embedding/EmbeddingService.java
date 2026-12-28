package app.hopps.chatbot.hoppler.shared.embedding;

import app.hopps.chatbot.hoppler.shared.config.HopplerConfig;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.model.embedding.onnx.OnnxEmbeddingModel;
import dev.langchain4j.model.embedding.onnx.PoolingMode;
import jakarta.enterprise.context.ApplicationScoped;
import java.nio.file.Files;
import java.nio.file.Path;
import org.jboss.logging.Logger;

/**
 * Turns a text into a vector of 384 numbers with a local multilingual model (ADR 0008). Texts with the same meaning get
 * vectors that point the same way, also when they use other words. Nothing leaves the service.
 */
@ApplicationScoped
public class EmbeddingService {
    /** Length of the vectors; the column {@code faq_entry.embedding} has the same size. */
    public static final int DIMENSIONS = 384;

    private static final Logger LOG = Logger.getLogger(EmbeddingService.class);

    private final Path modelDir;
    private volatile OnnxEmbeddingModel model;

    EmbeddingService(HopplerConfig config) {
        this.modelDir = Path.of(config.embedding().modelDir());
    }

    /** Whether the model files are in place. Without them the service runs, but finds no similar entries. */
    public boolean available() {
        return Files.isRegularFile(modelDir.resolve("model.onnx"))
                && Files.isRegularFile(modelDir.resolve("tokenizer.json"));
    }

    /** The vector of the text, scaled to length 1. */
    public Embedding embed(String text) {
        return model().embed(text).content();
    }

    private OnnxEmbeddingModel model() {
        OnnxEmbeddingModel loaded = model;
        if (loaded == null) {
            synchronized (this) {
                loaded = model;
                if (loaded == null) {
                    if (!available()) {
                        throw new IllegalStateException("Embedding model missing in " + modelDir.toAbsolutePath()
                                + ", run scripts/download-embedding-model.sh");
                    }
                    long start = System.nanoTime();
                    loaded = new OnnxEmbeddingModel(modelDir.resolve("model.onnx"), modelDir.resolve("tokenizer.json"),
                            PoolingMode.MEAN);
                    model = loaded;
                    LOG.infof("Embedding model loaded in %d ms", (System.nanoTime() - start) / 1_000_000);
                }
            }
        }
        return loaded;
    }
}
