package app.hopps.chatbot.hoppler.shared.budget;

import app.hopps.chatbot.hoppler.shared.domain.ConversationChannel;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@QuarkusTest
class TokenBudgetTest {

    @Inject
    TokenBudget budget;

    @Inject
    EntityManager entityManager;

    @BeforeEach
    @Transactional
    void clearUsage() {
        entityManager.createNativeQuery("delete from token_usage_daily").executeUpdate();
    }

    @Test
    void addsUpTokensOfAChannel() {
        budget.record(ConversationChannel.APP, 100, 20);
        budget.record(ConversationChannel.APP, 50, 5);
        budget.record(ConversationChannel.WEBSITE, 1, 1);

        assertEquals(175, budget.usedToday(ConversationChannel.APP));
        assertEquals(2, budget.usedToday(ConversationChannel.WEBSITE));
    }

    @Test
    void stopsAChannelOnceItsBudgetIsUsedUpAndLeavesTheOtherAlone() {
        assertDoesNotThrow(() -> budget.requireAvailable(ConversationChannel.WEBSITE));

        budget.record(ConversationChannel.WEBSITE, 900_000, 100_000);

        var e = assertThrows(BudgetExhaustedException.class,
                () -> budget.requireAvailable(ConversationChannel.WEBSITE));
        assertEquals(503, e.getResponse().getStatus());
        assertDoesNotThrow(() -> budget.requireAvailable(ConversationChannel.APP));
    }
}
