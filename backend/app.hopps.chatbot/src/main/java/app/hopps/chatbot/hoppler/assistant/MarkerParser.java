package app.hopps.chatbot.hoppler.assistant;

import java.util.Locale;

/**
 * Removes the marker {@code [[unknown]]} from a streamed answer. The assistant ends with it when the material does not
 * cover the question; the person must never see it. A marker can arrive split over several chunks, so the end of the
 * text is held back while it could still become the marker. Trailing whitespace is held back too, so the space before
 * the marker disappears with it.
 */
public final class MarkerParser {

    public static final String MARKER = "[[unknown]]";

    private final StringBuilder pending = new StringBuilder();
    private boolean unknown;

    /** Takes the next chunk and returns the text that is safe to send now. */
    public String accept(String chunk) {
        pending.append(chunk);
        StringBuilder out = new StringBuilder();
        for (int at = indexOfMarker(); at >= 0; at = indexOfMarker()) {
            unknown = true;
            out.append(stripTrailing(pending.substring(0, at)));
            pending.delete(0, at + MARKER.length());
        }
        int keep = heldBack();
        out.append(pending, 0, pending.length() - keep);
        pending.delete(0, pending.length() - keep);
        return out.toString();
    }

    /** Ends the answer and returns the text still held back. */
    public String finish() {
        String rest = stripTrailing(pending.toString());
        pending.setLength(0);
        return rest;
    }

    /** Whether the marker was seen. */
    public boolean unknown() {
        return unknown;
    }

    private int indexOfMarker() {
        return pending.toString().toLowerCase(Locale.ROOT).indexOf(MARKER);
    }

    /** Length of the end of the text that is whitespace, optionally behind the start of the marker. */
    private int heldBack() {
        String text = pending.toString().toLowerCase(Locale.ROOT);
        int end = text.length();
        for (int length = Math.min(MARKER.length() - 1, text.length()); length > 0; length--) {
            if (text.endsWith(MARKER.substring(0, length))) {
                end -= length;
                break;
            }
        }
        while (end > 0 && Character.isWhitespace(text.charAt(end - 1))) {
            end--;
        }
        return text.length() - end;
    }

    private static String stripTrailing(String text) {
        return text.stripTrailing();
    }
}
