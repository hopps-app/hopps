package app.hopps.chatbot.hoppler.shared.budget;

import app.hopps.chatbot.hoppler.shared.domain.ConversationChannel;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.ModelProvider;
import dev.langchain4j.model.chat.listener.ChatModelResponseContext;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.output.TokenUsage;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.enterprise.context.control.ActivateRequestContext;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;

import static org.junit.jupiter.api.Assertions.assertEquals;

@QuarkusTest
class TokenUsageListenerTest {

    @Inject
    TokenUsageListener listener;

    @Inject
    CallUsage usage;

    @Inject
    TokenBudget budget;

    @Inject
    EntityManager entityManager;

    @BeforeEach
    @Transactional
    void clearUsage() {
        entityManager.createNativeQuery("delete from token_usage_daily").executeUpdate();
    }

    @Test
    @ActivateRequestContext
    void countsCallsOfARequestWithAChannel() {
        usage.start(ConversationChannel.WEBSITE);

        listener.onResponse(response(new TokenUsage(120, 30)));
        listener.onResponse(response(new TokenUsage(10, 5)));

        assertEquals(130, usage.inputTokens());
        assertEquals(35, usage.outputTokens());
        assertEquals(165, budget.usedToday(ConversationChannel.WEBSITE));
    }

    @Test
    @ActivateRequestContext
    void ignoresCallsWithoutAChannel() {
        listener.onResponse(response(new TokenUsage(120, 30)));

        assertEquals(0, usage.inputTokens());
        assertEquals(0, budget.usedToday(ConversationChannel.APP));
        assertEquals(0, budget.usedToday(ConversationChannel.WEBSITE));
    }

    @Test
    void ignoresCallsOutsideARequest() {
        listener.onResponse(response(new TokenUsage(120, 30)));

        assertEquals(0, budget.usedToday(ConversationChannel.APP));
    }

    private static ChatModelResponseContext response(TokenUsage tokenUsage) {
        ChatResponse response = ChatResponse.builder()
                .aiMessage(AiMessage.from("Antwort"))
                .tokenUsage(tokenUsage)
                .build();
        ChatRequest request = ChatRequest.builder().messages(UserMessage.from("Frage")).build();
        return new ChatModelResponseContext(response, request, ModelProvider.OTHER, new HashMap<>());
    }
}
