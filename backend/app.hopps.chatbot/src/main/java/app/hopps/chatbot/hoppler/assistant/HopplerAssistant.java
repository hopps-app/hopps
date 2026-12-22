package app.hopps.chatbot.hoppler.assistant;

import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;
import io.quarkiverse.langchain4j.RegisterAiService;
import io.smallrye.mutiny.Multi;

/**
 * Explains from the material the {@link ContextAssembler} collected and streams the answer. It has no chat memory: the
 * last messages of the conversation are part of the prompt, so the service stays stateless.
 */
@RegisterAiService(modelName = "hoppler", chatMemoryProviderSupplier = RegisterAiService.NoChatMemoryProviderSupplier.class)
public interface HopplerAssistant {

    @SystemMessage(fromResource = "hoppler/prompts/system.txt")
    Multi<String> explain(@UserMessage String text, @V("material") String material,
            @V("recent") String recentMessages, @V("channel") String channel, @V("lang") String lang,
            @V("loggedIn") boolean loggedIn);
}
