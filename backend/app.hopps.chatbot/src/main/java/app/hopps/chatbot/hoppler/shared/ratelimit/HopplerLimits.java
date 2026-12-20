package app.hopps.chatbot.hoppler.shared.ratelimit;

import app.hopps.chatbot.hoppler.shared.config.HopplerConfig;
import app.hopps.chatbot.hoppler.shared.security.CallerIdentity;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.ClientErrorException;
import jakarta.ws.rs.core.Response;

import java.time.Duration;

/**
 * The limits of Hoppler's endpoints, applied per caller: logged-in users by their subject, anonymous visitors by client
 * IP. Every check throws a client error (400 or 429) when the limit is hit.
 */
@ApplicationScoped
public class HopplerLimits {

    private final HopplerConfig.Limits limits;
    private final RateLimiter rateLimiter;

    public HopplerLimits(HopplerConfig config, RateLimiter rateLimiter) {
        this.limits = config.limits();
        this.rateLimiter = rateLimiter;
    }

    /** Counts one message of the caller. */
    public void checkMessage(CallerIdentity caller, String clientIp) {
        if (caller.isAuthenticated()) {
            rateLimiter.acquire("message-user", caller.sub(), limits.userMessagesPerDay(), Duration.ofDays(1));
        } else {
            rateLimiter.acquire("message-ip", clientIp, limits.anonymousMessagesPerHour(), Duration.ofHours(1));
        }
    }

    /** Counts one report of an anonymous caller. Logged-in users are not limited here. */
    public void checkReport(CallerIdentity caller, String clientIp) {
        if (!caller.isAuthenticated()) {
            rateLimiter.acquire("report-ip", clientIp, limits.anonymousReportsPerDay(), Duration.ofDays(1));
        }
    }

    /** Counts one upload of an anonymous caller. Logged-in users are not limited here. */
    public void checkUpload(CallerIdentity caller, String clientIp) {
        if (!caller.isAuthenticated()) {
            rateLimiter.acquire("upload-ip", clientIp, limits.anonymousUploadsPerHour(), Duration.ofHours(1));
        }
    }

    /**
     * @throws BadRequestException
     *             when the text is longer than the limit
     */
    public void checkMessageLength(String text) {
        if (text != null && text.length() > limits.messageMaxChars()) {
            throw new BadRequestException("Message is longer than " + limits.messageMaxChars() + " characters");
        }
    }

    /**
     * @param messageCount
     *            messages the conversation already holds
     *
     * @throws ClientErrorException
     *             (429) when the conversation is full
     */
    public void checkConversationSize(long messageCount) {
        if (messageCount >= limits.messagesPerConversation()) {
            throw new ClientErrorException("This conversation is full, please start a new one",
                    Response.Status.TOO_MANY_REQUESTS);
        }
    }
}
