package app.hopps.chatbot.hoppler.shared.config;

import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;

/**
 * Settings of Hoppler, the AI assistant. Independent of the WhatsApp settings.
 */
@ConfigMapping(prefix = "hopps.chatbot.hoppler")
public interface HopplerConfig {
    /** Secret that signs the conversation tokens of anonymous (website) conversations. */
    String conversationSecret();

    Limits limits();

    Budget budget();

    Knowledge knowledge();

    Embedding embedding();

    Faq faq();

    Router router();

    /** Brakes against bots and runaway clients. */
    interface Limits {
        /** Longest accepted message. */
        @WithDefault("2000")
        int messageMaxChars();

        /** Messages one conversation may hold. */
        @WithDefault("40")
        int messagesPerConversation();

        /** Messages per client IP and hour, for anonymous callers. */
        @WithDefault("30")
        int anonymousMessagesPerHour();

        /** Messages per logged-in user and day. */
        @WithDefault("200")
        int userMessagesPerDay();

        /** Reports per client IP and day, for anonymous callers. */
        @WithDefault("10")
        int anonymousReportsPerDay();

        /** Uploads per client IP and hour, for anonymous callers. */
        @WithDefault("10")
        int anonymousUploadsPerHour();
    }

    /** Upper bound of the language model use, so a cost spike stops by itself. */
    interface Budget {
        DailyTokens dailyTokens();
    }

    /** Input and output tokens per UTC day and channel. */
    interface DailyTokens {
        @WithDefault("2000000")
        long app();

        @WithDefault("1000000")
        long website();
    }

    /** Size limits of the FAQ and the knowledge articles, checked at startup. */
    interface Knowledge {
        /** Longest accepted article body, in characters. */
        @WithDefault("7000")
        int articleMaxChars();

        /** Estimated tokens (characters / 4) the FAQ index sent to the router may take. */
        @WithDefault("6000")
        int faqIndexMaxTokens();

        /** Estimated tokens (characters / 4) the article index sent to the router may take. */
        @WithDefault("2000")
        int articleIndexMaxTokens();
    }

    /** The local model that turns a text into a vector (ADR 0008). */
    interface Embedding {
        /** Folder with {@code model.onnx} and {@code tokenizer.json}; see scripts/download-embedding-model.sh. */
        @WithDefault("embedding-model")
        String modelDir();
    }

    /** How much of the FAQ the intent router reads: the closest entries by meaning, not the whole list. */
    interface Router {
        /** FAQ entries listed for the router, the closest to the question first. */
        @WithDefault("15")
        int faqCandidates();

    }

    /** Hints about FAQ entries that ask almost the same. */
    interface Faq {
        /** Lowest cosine similarity (0 to 1) at which an entry is shown as similar. */
        @WithDefault("0.45")
        double similarityThreshold();

        /** Most similar entries shown. */
        @WithDefault("5")
        int similarMax();
    }
}
