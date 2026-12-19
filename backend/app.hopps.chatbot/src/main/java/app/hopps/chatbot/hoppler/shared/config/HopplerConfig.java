package app.hopps.chatbot.hoppler.shared.config;

import io.smallrye.config.ConfigMapping;

/**
 * Settings of Hoppler, the AI assistant. Independent of the WhatsApp settings.
 */
@ConfigMapping(prefix = "hopps.chatbot.hoppler")
public interface HopplerConfig {
    /** Secret that signs the conversation tokens of anonymous (website) conversations. */
    String conversationSecret();
}
