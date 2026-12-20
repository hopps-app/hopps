package app.hopps.chatbot.hoppler.conversation.service;

import app.hopps.chatbot.hoppler.shared.config.HopplerConfig;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConversationTokensTest {

    private final ConversationTokens tokens = tokensWithSecret("secret");

    @Test
    void verifiesATokenItSigned() {
        UUID id = UUID.randomUUID();

        assertEquals(Optional.of(id), tokens.verify(tokens.sign(id)));
    }

    @Test
    void rejectsTokenSignedWithOtherSecret() {
        String token = tokensWithSecret("other").sign(UUID.randomUUID());

        assertTrue(tokens.verify(token).isEmpty());
    }

    @Test
    void rejectsTokenOfAnotherConversation() {
        String mine = tokens.sign(UUID.randomUUID());
        String theirs = tokens.sign(UUID.randomUUID());
        String forged = theirs.substring(0, theirs.indexOf('.')) + mine.substring(mine.indexOf('.'));

        assertTrue(tokens.verify(forged).isEmpty());
    }

    @Test
    void rejectsMissingOrMalformedTokens() {
        assertTrue(tokens.verify(null).isEmpty());
        assertTrue(tokens.verify("").isEmpty());
        assertTrue(tokens.verify("no-dot").isEmpty());
        assertTrue(tokens.verify(".abc").isEmpty());
        assertTrue(tokens.verify("abc.").isEmpty());
        assertTrue(tokens.verify("not base64!.not base64!").isEmpty());
    }

    private static ConversationTokens tokensWithSecret(String secret) {
        HopplerConfig config = Mockito.mock(HopplerConfig.class);
        Mockito.when(config.conversationSecret()).thenReturn(secret);
        return new ConversationTokens(config);
    }
}
