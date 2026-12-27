package app.hopps.chatbot.hoppler.report.service;

import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;
import io.quarkiverse.langchain4j.RegisterAiService;
import io.smallrye.mutiny.Multi;

/**
 * Leads the conversation of a report: asks the short follow-up questions of the kind and says with {@code [[report]]}
 * when it has enough for a draft. Like the other assistants it has no chat memory; the last messages are part of the
 * prompt. One shared prompt takes the text of the kind as a variable.
 */
@RegisterAiService(modelName = "hoppler", chatMemoryProviderSupplier = RegisterAiService.NoChatMemoryProviderSupplier.class)
public interface ReportAssistant {

    @SystemMessage(fromResource = "hoppler/prompts/report-assistant.txt")
    Multi<String> ask(@UserMessage String text, @V("instructions") String instructions,
            @V("maxFollowUps") int maxFollowUps, @V("asked") int asked, @V("recent") String recentMessages,
            @V("lang") String lang, @V("loggedIn") boolean loggedIn);
}
