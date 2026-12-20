package app.hopps.chatbot.hoppler.conversation.service;

import app.hopps.chatbot.hoppler.shared.config.HopplerConfig;
import jakarta.enterprise.context.ApplicationScoped;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;

/**
 * Binds an anonymous (website) visitor to its conversation. The token is {@code base64url(conversationId)} and the
 * base64url HMAC-SHA256 of it, joined by a dot, keyed with {@code HOPPLER_CONVERSATION_SECRET}. It is returned when the
 * conversation starts and has to accompany every later anonymous call.
 */
@ApplicationScoped
public class ConversationTokens {

    private static final String ALGORITHM = "HmacSHA256";
    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder DECODER = Base64.getUrlDecoder();

    private final byte[] secret;

    public ConversationTokens(HopplerConfig config) {
        this.secret = config.conversationSecret().getBytes(StandardCharsets.UTF_8);
    }

    public String sign(UUID conversationId) {
        String payload = ENCODER.encodeToString(conversationId.toString().getBytes(StandardCharsets.UTF_8));
        return payload + "." + ENCODER.encodeToString(mac(payload));
    }

    /**
     * Returns the conversation the token was issued for, or empty when the token is missing, malformed or was not
     * signed with this secret.
     */
    public Optional<UUID> verify(String token) {
        if (token == null) {
            return Optional.empty();
        }
        int dot = token.indexOf('.');
        if (dot <= 0 || dot == token.length() - 1) {
            return Optional.empty();
        }
        String payload = token.substring(0, dot);
        try {
            byte[] signature = DECODER.decode(token.substring(dot + 1));
            if (!MessageDigest.isEqual(mac(payload), signature)) {
                return Optional.empty();
            }
            return Optional.of(UUID.fromString(new String(DECODER.decode(payload), StandardCharsets.UTF_8)));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    private byte[] mac(String payload) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(new SecretKeySpec(secret, ALGORITHM));
            return mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA256 is not available", e);
        }
    }
}
