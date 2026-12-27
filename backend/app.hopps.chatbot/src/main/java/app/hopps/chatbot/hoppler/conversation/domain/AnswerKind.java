package app.hopps.chatbot.hoppler.conversation.domain;

/**
 * How Hoppler answered: with a stored FAQ answer, with an explanation, or by saying it does not know. In report mode it
 * asks a follow-up question, offers to attach a screenshot or hands over the draft of the report.
 */
public enum AnswerKind {
    FAQ, EXPLAIN, UNKNOWN, REPORT_QUESTION, REPORT_SCREENSHOT, REPORT_DRAFT
}
