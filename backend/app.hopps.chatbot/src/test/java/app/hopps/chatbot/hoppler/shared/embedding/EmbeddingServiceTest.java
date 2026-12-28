package app.hopps.chatbot.hoppler.shared.embedding;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.store.embedding.CosineSimilarity;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

@QuarkusTest
class EmbeddingServiceTest {
    @Inject
    EmbeddingService embeddings;

    @Test
    void vectorsHaveTheColumnLength() {
        Assumptions.assumeTrue(embeddings.available(), "run scripts/download-embedding-model.sh");
        assertEquals(EmbeddingService.DIMENSIONS, embeddings.embed("Wie lege ich einen Bommel an?").dimension());
    }

    @Test
    void sameMeaningWithOtherWordsIsCloserThanDifferentMeaning() {
        Assumptions.assumeTrue(embeddings.available(), "run scripts/download-embedding-model.sh");
        Embedding question = embeddings.embed("Konto hinzufügen");
        double paraphrase = CosineSimilarity.between(question, embeddings.embed("Konto anlegen"));
        double other = CosineSimilarity.between(question, embeddings.embed("Was kostet hopps?"));
        assertTrue(paraphrase > 0.6, "paraphrase " + paraphrase);
        assertTrue(other < 0.4, "other " + other);
    }
}
