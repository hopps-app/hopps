package app.hopps.report.model;

import app.hopps.report.domain.ReportSource;

/**
 * Who sent a report. For a logged-in person name, e-mail and organization come from their account; for a website
 * visitor it is what the person gave once, and every value may be missing.
 */
public record ReportContact(ReportSource source, String name, String email, String organizationName,
        Long organizationId, String userSub) {

    /** A website visitor who gave nothing. */
    public static ReportContact anonymousWebsite() {
        return new ReportContact(ReportSource.WEBSITE, null, null, null, null, null);
    }
}
