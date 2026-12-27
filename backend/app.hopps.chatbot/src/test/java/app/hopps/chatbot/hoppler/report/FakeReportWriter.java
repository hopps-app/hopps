package app.hopps.chatbot.hoppler.report;

import app.hopps.chatbot.hoppler.report.service.ReportWriter;

import java.util.ArrayDeque;
import java.util.Deque;

/** Returns the prepared answers one after the other and remembers what it was asked. */
public class FakeReportWriter implements ReportWriter {

    public final Deque<String> answers = new ArrayDeque<>();
    public int calls;
    public String lastType;
    public String lastInstructions;
    public String lastTopics;

    public FakeReportWriter answer(String... texts) {
        answers.addAll(java.util.List.of(texts));
        return this;
    }

    @Override
    public String write(String transcript, String type, String instructions, String lang, String topics) {
        calls++;
        lastType = type;
        lastInstructions = instructions;
        lastTopics = topics;
        return answers.poll();
    }
}
