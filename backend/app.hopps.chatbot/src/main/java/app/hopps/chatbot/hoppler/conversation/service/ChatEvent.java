package app.hopps.chatbot.hoppler.conversation.service;

import app.hopps.chatbot.hoppler.conversation.domain.AnswerKind;

/** What an answer sends to the person: text chunks, then one {@code Done}. */
public sealed interface ChatEvent {

    record Text(String text) implements ChatEvent {
    }

    /**
     * @param faqId
     *            the FAQ entry, only when {@code kind} is {@code FAQ}
     */
    record Done(AnswerKind kind, String faqId) implements ChatEvent {
    }
}
