package app.hopps.chatbot.hoppler.assistant;

import java.util.List;

/**
 * What the assistant gets to explain from.
 *
 * @param material
 *            article texts and FAQ answers as one text for the system prompt
 * @param articleIds
 *            the articles in the material, stored on the answer so a follow-up keeps them
 * @param fallback
 *            no article was selected or known, so the articles of the topic (or all) were loaded
 */
public record AssistantContext(String material, List<String> articleIds, boolean fallback) {
}
