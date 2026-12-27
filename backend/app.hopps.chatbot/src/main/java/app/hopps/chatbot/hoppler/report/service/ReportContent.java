package app.hopps.chatbot.hoppler.report.service;

import app.hopps.chatbot.hoppler.shared.domain.ReportType;
import app.hopps.chatbot.hoppler.shared.domain.Topic;

/** What the {@link ReportWriter} wrote, checked: the topic is one of the fixed codes. */
public record ReportContent(ReportType type, Topic topic, String title, String description) {
}
