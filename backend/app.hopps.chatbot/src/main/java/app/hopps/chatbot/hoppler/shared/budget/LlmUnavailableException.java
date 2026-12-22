package app.hopps.chatbot.hoppler.shared.budget;

import jakarta.ws.rs.ServiceUnavailableException;

/** The language model did not answer. Answered as 503 so the widget offers the fallback form. */
public class LlmUnavailableException extends ServiceUnavailableException {

    public static final String CODE = "HOPPLER_LLM_UNAVAILABLE";

    public LlmUnavailableException() {
        super(CODE);
    }
}
