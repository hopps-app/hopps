package app.hopps.chatbot.hoppler.shared.budget;

import app.hopps.chatbot.hoppler.shared.domain.ConversationChannel;
import jakarta.enterprise.context.RequestScoped;

/**
 * Tokens used by the model calls of the current request. The chat service sets the channel before it calls a model;
 * calls without a channel (the WhatsApp assistant) are not counted. After the answer, the totals go onto the message.
 */
@RequestScoped
public class CallUsage {

    private ConversationChannel channel;
    private long inputTokens;
    private long outputTokens;

    public void start(ConversationChannel channel) {
        this.channel = channel;
        this.inputTokens = 0;
        this.outputTokens = 0;
    }

    public ConversationChannel channel() {
        return channel;
    }

    public void add(long input, long output) {
        this.inputTokens += input;
        this.outputTokens += output;
    }

    public long inputTokens() {
        return inputTokens;
    }

    public long outputTokens() {
        return outputTokens;
    }
}
