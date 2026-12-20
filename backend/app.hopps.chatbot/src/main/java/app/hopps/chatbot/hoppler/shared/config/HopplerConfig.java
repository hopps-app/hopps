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
}
