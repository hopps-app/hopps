package app.hopps.chatbot.hoppler.forward.repository;

import app.hopps.chatbot.hoppler.forward.domain.QuestionStatusChange;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class QuestionStatusChangeRepository implements PanacheRepository<QuestionStatusChange> {

    /** The history of a report, oldest first. */
    public List<QuestionStatusChange> listByQuestion(UUID questionId) {
        return list("questionId = ?1 order by changedAt, id", questionId);
    }

    public void deleteByQuestion(UUID questionId) {
        delete("questionId", questionId);
    }
}
