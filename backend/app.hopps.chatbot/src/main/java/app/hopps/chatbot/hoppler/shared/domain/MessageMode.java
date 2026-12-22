package app.hopps.chatbot.hoppler.shared.domain;

/** What a message is meant for. {@code ASK} is a question, the others start a report to the team. */
public enum MessageMode {
    ASK, FEATURE, BUG, COMPLAINT
}
