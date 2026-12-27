package app.hopps.chatbot.hoppler.assistant;

import app.hopps.chatbot.hoppler.shared.domain.ReportType;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

/**
 * Removes the markers of report mode from a streamed answer: {@code [[report]]} when the assistant has enough for a
 * draft, {@code [[choices: a | b | c]]} with the answers to offer as cards and, in a normal answer,
 * {@code [[suggest:BUG]]} when the message sounds like something to report. The person never sees them. A marker can
 * arrive split over several chunks, so the end of the text is held back while it could still become a marker.
 */
public final class ReportMarkerParser {

    static final int MAX_CHOICES = 4;
    static final int MAX_CHOICE_LENGTH = 60;
    /** An open {@code [[} without a closing one after this many characters is plain text. */
    private static final int MAX_MARKER_LENGTH = 400;

    private final StringBuilder pending = new StringBuilder();
    private final LinkedHashSet<String> choices = new LinkedHashSet<>();
    private boolean report;
    private ReportType suggested;

    /** Takes the next chunk and returns the text that is safe to send now. */
    public String accept(String chunk) {
        pending.append(chunk);
        StringBuilder out = new StringBuilder();
        while (true) {
            int open = pending.indexOf("[[");
            if (open < 0) {
                break;
            }
            int close = pending.indexOf("]]", open);
            if (close < 0) {
                if (pending.length() - open > MAX_MARKER_LENGTH) {
                    out.append(pending, 0, open + 2);
                    pending.delete(0, open + 2);
                    continue;
                }
                // possibly the start of a marker: send what is before it, keep it and the whitespace in front
                String before = pending.substring(0, open);
                String sendable = before.stripTrailing();
                out.append(sendable);
                pending.delete(0, sendable.length());
                return out.toString();
            }
            String body = pending.substring(open + 2, close).strip();
            if (isMarker(body)) {
                out.append(pending.substring(0, open).stripTrailing());
                pending.delete(0, close + 2);
                take(body);
            } else {
                out.append(pending, 0, close + 2);
                pending.delete(0, close + 2);
            }
        }
        // no marker open: hold back trailing whitespace and a single bracket that may start one
        int keep = heldBack();
        out.append(pending, 0, pending.length() - keep);
        pending.delete(0, pending.length() - keep);
        return out.toString();
    }

    /** Ends the answer and returns the text still held back. */
    public String finish() {
        String rest = pending.toString().stripTrailing();
        pending.setLength(0);
        return rest;
    }

    /** Whether the assistant asked for the draft. */
    public boolean reportRequested() {
        return report;
    }

    /** The kind of report the assistant suggests, {@code null} when it did not. Open questions are never suggested. */
    public ReportType suggested() {
        return suggested;
    }

    /** The answers to offer, at most four plain strings. */
    public List<String> choices() {
        return new ArrayList<>(choices);
    }

    private static boolean isMarker(String body) {
        String lower = body.toLowerCase(Locale.ROOT);
        return lower.equals("report") || lower.startsWith("choices:") || lower.startsWith("suggest:");
    }

    private void take(String body) {
        if (body.equalsIgnoreCase("report")) {
            report = true;
            return;
        }
        if (body.toLowerCase(Locale.ROOT).startsWith("suggest:")) {
            String name = body.substring("suggest:".length()).strip().toUpperCase(Locale.ROOT);
            for (ReportType type : new ReportType[] { ReportType.BUG, ReportType.FEATURE, ReportType.COMPLAINT }) {
                if (type.name().equals(name)) {
                    suggested = type;
                }
            }
            return;
        }
        for (String choice : body.substring("choices:".length()).split("\\|")) {
            String text = choice.strip();
            if (!text.isEmpty() && choices.size() < MAX_CHOICES) {
                choices.add(text.length() <= MAX_CHOICE_LENGTH ? text : text.substring(0, MAX_CHOICE_LENGTH).strip());
            }
        }
    }

    private int heldBack() {
        int end = pending.length();
        if (end > 0 && pending.charAt(end - 1) == '[') {
            end--;
        }
        while (end > 0 && Character.isWhitespace(pending.charAt(end - 1))) {
            end--;
        }
        return pending.length() - end;
    }
}
