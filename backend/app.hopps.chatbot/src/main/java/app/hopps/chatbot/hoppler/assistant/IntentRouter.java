package app.hopps.chatbot.hoppler.assistant;

import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;
import io.quarkiverse.langchain4j.RegisterAiService;

/**
 * One small model call that decides how a question is answered. It reads the question and the two indexes, never FAQ
 * answers or article texts, and returns a JSON object that {@link RoutingService} validates.
 */
@RegisterAiService(modelName = "hoppler", chatMemoryProviderSupplier = RegisterAiService.NoChatMemoryProviderSupplier.class)
public interface IntentRouter {

    @SystemMessage(fromResource = "hoppler/prompts/router.txt")
    String route(@UserMessage String question, @V("recent") String recentMessages, @V("explain") boolean explain,
            @V("faqIndex") String faqIndex, @V("articleIndex") String articleIndex);
}
