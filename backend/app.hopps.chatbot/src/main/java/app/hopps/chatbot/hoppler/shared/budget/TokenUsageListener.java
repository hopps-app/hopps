package app.hopps.chatbot.hoppler.shared.budget;

import dev.langchain4j.model.chat.listener.ChatModelListener;
import dev.langchain4j.model.chat.listener.ChatModelResponseContext;
import dev.langchain4j.model.output.TokenUsage;
import app.hopps.chatbot.hoppler.shared.domain.ConversationChannel;
import io.quarkus.arc.Arc;
import io.smallrye.mutiny.infrastructure.Infrastructure;
import io.vertx.core.Context;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;

/**
 * Counts the tokens of every model call made while a Hoppler request has set its channel ({@link CallUsage}), both into
 * the daily budget and into the totals of the request. Model calls outside such a request are ignored.
 */
@ApplicationScoped
public class TokenUsageListener implements ChatModelListener {

    @Inject
    Instance<CallUsage> usage;

    @Inject
    TokenBudget budget;

    @Override
    public void onResponse(ChatModelResponseContext context) {
        if (!Arc.container().requestContext().isActive()) {
            return;
        }
        CallUsage current = usage.get();
        TokenUsage tokens = context.chatResponse().tokenUsage();
        if (current.channel() == null || tokens == null) {
            return;
        }
        long input = tokens.inputTokenCount() == null ? 0 : tokens.inputTokenCount();
        long output = tokens.outputTokenCount() == null ? 0 : tokens.outputTokenCount();
        current.add(input, output);

        ConversationChannel channel = current.channel();
        if (Context.isOnEventLoopThread()) {
            // A streamed answer ends on the event loop, where the database must not be touched
            Infrastructure.getDefaultWorkerPool().execute(() -> budget.record(channel, input, output));
        } else {
            budget.record(channel, input, output);
        }
    }
}
