package app.hopps.chatbot.chat.model;

/**
 * A message from a user, independent of the channel it arrived on.
 *
 * @param conversationId
 *            stable id of the conversation, prefixed with the channel (e.g. {@code whatsapp:4917612345678}); also the
 *            key of the chat memory
 * @param senderPhoneNumber
 *            international format, digits only; identifies the sender towards org
 * @param senderName
 *            profile name, may be {@code null}
 * @param text
 *            message text or caption, may be {@code null}
 * @param attachment
 *            attached file, may be {@code null}
 * @param action
 *            payload of a pressed button (e.g. {@code hopps-accept:<token>}), may be {@code null}
 */
public record IncomingChatMessage(
        String conversationId,
        String senderPhoneNumber,
        String senderName,
        String text,
        Attachment attachment,
        String action) {

    /**
     * The conversation for log lines: the id holds the sender's phone number, so only its last four characters stay.
     */
    public String logId() {
        int prefixEnd = conversationId.indexOf(':') + 1;
        int visibleFrom = Math.max(prefixEnd, conversationId.length() - 4);
        return conversationId.substring(0, prefixEnd) + "***" + conversationId.substring(visibleFrom);
    }

    public boolean hasAttachment() {
        return attachment != null;
    }

    public boolean hasText() {
        return text != null && !text.isBlank();
    }
}
