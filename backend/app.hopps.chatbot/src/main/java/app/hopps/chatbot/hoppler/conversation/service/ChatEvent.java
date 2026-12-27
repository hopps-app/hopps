package app.hopps.chatbot.hoppler.conversation.service;

import app.hopps.chatbot.hoppler.conversation.domain.AnswerKind;
import app.hopps.chatbot.hoppler.report.kind.ReportDraft;

import java.util.List;

/** What an answer sends to the person: text chunks, then one {@code Done}. */
public sealed interface ChatEvent {

    record Text(String text) implements ChatEvent {
    }

    /**
     * @param faqId
     *            the FAQ entry, only when {@code kind} is {@code FAQ}
     * @param choices
     *            answers to offer as cards, report mode only
     * @param draft
     *            the report to check, only when {@code kind} is {@code REPORT_DRAFT}
     */
    record Done(AnswerKind kind, String faqId, List<String> choices, ReportDraft draft) implements ChatEvent {

        public Done {
            choices = choices == null ? List.of() : List.copyOf(choices);
        }

        public Done(AnswerKind kind, String faqId) {
            this(kind, faqId, List.of(), null);
        }
    }
}
