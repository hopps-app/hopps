package app.hopps.chatbot.hoppler.shared.budget;

import jakarta.ws.rs.ServiceUnavailableException;

/** The daily token budget of a channel is used up. Answered as 503 so the widget offers the fallback form. */
public class BudgetExhaustedException extends ServiceUnavailableException {

    public static final String CODE = "HOPPLER_BUDGET_EXHAUSTED";

    public BudgetExhaustedException() {
        super(CODE);
    }
}
