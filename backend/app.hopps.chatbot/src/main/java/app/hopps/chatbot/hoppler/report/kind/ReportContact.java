package app.hopps.chatbot.hoppler.report.kind;

import app.hopps.chatbot.hoppler.report.domain.ReportSource;

/**
 * Who sent a report. Logged in, the data comes from the token and from org and Hoppler never asks for it; on the
 * website it is what the person gave once, and every value may be missing.
 */
public record ReportContact(ReportSource source, String name, String email, String organizationName,
        Long organizationId, String userSub) {

    /** A website visitor who gave nothing. */
    public static ReportContact anonymousWebsite() {
        return new ReportContact(ReportSource.WEBSITE, null, null, null, null, null);
    }
}
