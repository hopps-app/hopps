package app.hopps.chatbot.chat.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class IncomingChatMessageTest {

    @Test
    void logIdHidesThePhoneNumber() {
        assertEquals("whatsapp:***5678", message("whatsapp:4917612345678").logId());
        assertEquals("whatsapp:***12", message("whatsapp:12").logId());
    }

    private static IncomingChatMessage message(String conversationId) {
        return new IncomingChatMessage(conversationId, "4917612345678", null, null, null, null);
    }
}
