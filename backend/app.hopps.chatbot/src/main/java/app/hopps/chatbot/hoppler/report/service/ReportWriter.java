package app.hopps.chatbot.hoppler.report.service;

import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;
import io.quarkiverse.langchain4j.RegisterAiService;

/**
 * Writes the draft of a report from the conversation. RegioAI does not enforce a response format, so the answer is a
 * JSON text that {@link ReportDrafter} validates. One shared prompt takes the text of the kind as a variable.
 */
@RegisterAiService(modelName = "hoppler", chatMemoryProviderSupplier = RegisterAiService.NoChatMemoryProviderSupplier.class)
public interface ReportWriter {

    @SystemMessage(fromResource = "hoppler/prompts/report-writer.txt")
    String write(@UserMessage String transcript, @V("type") String type, @V("instructions") String instructions,
            @V("lang") String lang, @V("topics") String topics);
}
