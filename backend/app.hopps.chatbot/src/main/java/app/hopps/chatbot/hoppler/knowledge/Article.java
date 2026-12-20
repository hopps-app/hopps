package app.hopps.chatbot.hoppler.knowledge;

import app.hopps.chatbot.hoppler.shared.domain.Topic;

import java.time.LocalDate;

/**
 * A knowledge article: a simple guide to one function of hopps. The router sees only id, title, summary and topic, the
 * body goes to the model when the article was picked.
 */
public record Article(String id, String title, String summary, Topic topic, LocalDate updated, String body) {
}
