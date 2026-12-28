package app.hopps.chatbot.hoppler.report.kind;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

/**
 * What the widget and the assistant need to know about a kind.
 * <p>
 * The two instruction texts are the contents of the kind's prompt files, read once. They are no prompt paths:
 * {@code @SystemMessage(fromResource = ...)} is fixed at compile time, so one AI service cannot pick another file per
 * kind. The kind passes its text in as a variable instead.
 *
 * @param maxFollowUps
 *            how many questions the assistant asks after the first description
 * @param followUpInstructions
 *            which questions it asks, for the system prompt of the chat
 * @param writerInstructions
 *            what the draft emphasizes, for the {@code ReportWriter}
 */
public record ReportFlow(int maxFollowUps, boolean acceptsScreenshots, String followUpInstructions,
        String writerInstructions) {

    /** Loads {@code hoppler/prompts/report/<name>-followup.txt} and {@code <name>-writer.txt}. */
    public static ReportFlow fromResources(String name, int maxFollowUps, boolean acceptsScreenshots) {
        return new ReportFlow(maxFollowUps, acceptsScreenshots, read(name + "-followup.txt"),
                read(name + "-writer.txt"));
    }

    /** A kind that asks nothing and takes no screenshots: loads {@code hoppler/prompts/report/<name>-writer.txt}. */
    public static ReportFlow writerOnly(String name) {
        return new ReportFlow(0, false, "", read(name + "-writer.txt"));
    }

    private static String read(String file) {
        String path = "hoppler/prompts/report/" + file;
        try (InputStream in = ReportFlow.class.getClassLoader().getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalStateException("Prompt file is missing: " + path);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).strip();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
