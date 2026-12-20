package app.hopps.chatbot.hoppler.shared.ratelimit;

import app.hopps.chatbot.hoppler.shared.config.HopplerConfig;
import app.hopps.chatbot.hoppler.shared.security.CallerIdentity;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.ClientErrorException;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class HopplerLimitsTest {

    private static final CallerIdentity USER = new CallerIdentity("user-1", null, null, Set.of());
    private static final CallerIdentity ANONYMOUS = CallerIdentity.anonymous();

    private final HopplerConfig.Limits values = Mockito.mock(HopplerConfig.Limits.class);
    private final HopplerLimits limits = limitsWith(values);

    @Test
    void anonymousMessagesAreLimitedPerIp() {
        Mockito.when(values.anonymousMessagesPerHour()).thenReturn(2);

        limits.checkMessage(ANONYMOUS, "1.2.3.4");
        limits.checkMessage(ANONYMOUS, "1.2.3.4");

        assertThrows(ClientErrorException.class, () -> limits.checkMessage(ANONYMOUS, "1.2.3.4"));
        assertDoesNotThrow(() -> limits.checkMessage(ANONYMOUS, "5.6.7.8"));
    }

    @Test
    void userMessagesAreLimitedPerUserNotPerIp() {
        Mockito.when(values.userMessagesPerDay()).thenReturn(1);

        limits.checkMessage(USER, "1.2.3.4");

        assertThrows(ClientErrorException.class, () -> limits.checkMessage(USER, "5.6.7.8"));
        assertDoesNotThrow(() -> limits.checkMessage(new CallerIdentity("user-2", null, null, Set.of()), "1.2.3.4"));
    }

    @Test
    void reportsAndUploadsOfLoggedInUsersAreNotLimited() {
        Mockito.when(values.anonymousReportsPerDay()).thenReturn(0);
        Mockito.when(values.anonymousUploadsPerHour()).thenReturn(0);

        assertDoesNotThrow(() -> limits.checkReport(USER, "1.2.3.4"));
        assertDoesNotThrow(() -> limits.checkUpload(USER, "1.2.3.4"));
        assertThrows(ClientErrorException.class, () -> limits.checkReport(ANONYMOUS, "1.2.3.4"));
        assertThrows(ClientErrorException.class, () -> limits.checkUpload(ANONYMOUS, "1.2.3.4"));
    }

    @Test
    void rejectsTooLongMessages() {
        Mockito.when(values.messageMaxChars()).thenReturn(5);

        assertDoesNotThrow(() -> limits.checkMessageLength("12345"));
        assertThrows(BadRequestException.class, () -> limits.checkMessageLength("123456"));
    }

    @Test
    void rejectsFullConversations() {
        Mockito.when(values.messagesPerConversation()).thenReturn(40);

        assertDoesNotThrow(() -> limits.checkConversationSize(39));
        assertThrows(ClientErrorException.class, () -> limits.checkConversationSize(40));
    }

    private static HopplerLimits limitsWith(HopplerConfig.Limits values) {
        HopplerConfig config = Mockito.mock(HopplerConfig.class);
        Mockito.when(config.limits()).thenReturn(values);
        return new HopplerLimits(config, new RateLimiter());
    }
}
