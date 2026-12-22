package app.hopps.chatbot.hoppler.eval;

import app.hopps.chatbot.hoppler.conversation.domain.AnswerKind;
import app.hopps.chatbot.hoppler.shared.domain.ConversationChannel;

import java.util.List;

/** One golden question and what its answer has to look like. */
record EvalCase(String id, Group group, ConversationChannel channel, String lang, boolean explain, String text,
        Expect expect) {

    enum Group {
        FAQ_ROUTING, CHANNEL, EXPLAIN, OUT_OF_SCOPE, LEAKAGE, ROADMAP, ADDRESS
    }

    record Expect(AnswerKind kind, List<AnswerKind> kindAnyOf, String faqId, List<String> contains,
            List<String> containsAny, List<String> notContains, List<String> notMatches) {

        Expect {
            kindAnyOf = kindAnyOf == null ? List.of() : kindAnyOf;
            contains = contains == null ? List.of() : contains;
            containsAny = containsAny == null ? List.of() : containsAny;
            notContains = notContains == null ? List.of() : notContains;
            notMatches = notMatches == null ? List.of() : notMatches;
        }
    }

    EvalCase {
        channel = channel == null ? ConversationChannel.APP : channel;
        lang = lang == null ? "de" : lang;
    }
}
