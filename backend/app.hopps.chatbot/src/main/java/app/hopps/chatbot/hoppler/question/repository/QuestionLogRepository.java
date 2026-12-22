package app.hopps.chatbot.hoppler.question.repository;

import app.hopps.chatbot.hoppler.question.domain.QuestionLogEntry;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class QuestionLogRepository implements PanacheRepository<QuestionLogEntry> {
}
