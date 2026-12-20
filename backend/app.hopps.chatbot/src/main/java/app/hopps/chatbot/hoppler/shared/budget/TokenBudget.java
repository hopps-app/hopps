package app.hopps.chatbot.hoppler.shared.budget;

import app.hopps.chatbot.hoppler.shared.domain.ConversationChannel;
import app.hopps.chatbot.hoppler.shared.config.HopplerConfig;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;

/**
 * Counts the language model tokens used per UTC day and channel in {@code token_usage_daily} and stops answering once a
 * channel has used up its daily budget.
 */
@ApplicationScoped
public class TokenBudget {

    private final EntityManager entityManager;
    private final HopplerConfig.DailyTokens limits;
    private final Clock clock;

    @Inject
    public TokenBudget(EntityManager entityManager, HopplerConfig config) {
        this(entityManager, config, Clock.systemUTC());
    }

    TokenBudget(EntityManager entityManager, HopplerConfig config, Clock clock) {
        this.entityManager = entityManager;
        this.limits = config.budget().dailyTokens();
        this.clock = clock;
    }

    /**
     * @throws BudgetExhaustedException
     *             (503) when the channel has used up today's budget
     */
    @Transactional
    public void requireAvailable(ConversationChannel channel) {
        if (usedToday(channel) >= limitOf(channel)) {
            throw new BudgetExhaustedException();
        }
    }

    /** Adds the tokens of one model call to today's usage of the channel. */
    @Transactional
    public void record(ConversationChannel channel, long inputTokens, long outputTokens) {
        entityManager.createNativeQuery("""
                insert into token_usage_daily (day, channel, input_tokens, output_tokens, requests)
                values (:day, :channel, :input, :output, 1)
                on conflict (day, channel) do update set
                    input_tokens = token_usage_daily.input_tokens + excluded.input_tokens,
                    output_tokens = token_usage_daily.output_tokens + excluded.output_tokens,
                    requests = token_usage_daily.requests + 1
                """)
                .setParameter("day", today())
                .setParameter("channel", channel.name())
                .setParameter("input", inputTokens)
                .setParameter("output", outputTokens)
                .executeUpdate();
    }

    /** Input plus output tokens used today by the channel. */
    @Transactional
    public long usedToday(ConversationChannel channel) {
        Number used = (Number) entityManager.createNativeQuery(
                "select coalesce(sum(input_tokens + output_tokens), 0) from token_usage_daily where day = :day and channel = :channel")
                .setParameter("day", today())
                .setParameter("channel", channel.name())
                .getSingleResult();
        return used.longValue();
    }

    private long limitOf(ConversationChannel channel) {
        return switch (channel) {
            case APP -> limits.app();
            case WEBSITE -> limits.website();
        };
    }

    private LocalDate today() {
        return LocalDate.now(clock.withZone(ZoneOffset.UTC));
    }
}
