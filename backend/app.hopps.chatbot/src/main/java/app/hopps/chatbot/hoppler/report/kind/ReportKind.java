package app.hopps.chatbot.hoppler.report.kind;

import app.hopps.chatbot.hoppler.shared.domain.ReportType;

/**
 * One kind of report: bug, feature request, complaint or forwarded question. A new kind is one class and two prompt
 * files; the chat service does not change.
 */
public interface ReportKind {

    ReportType type();

    ReportFlow flow();

    /** Turns the conversation into a draft for the person to check. Stores nothing. */
    ReportDraft draft(ReportContext context);

    /** Stores the draft the person confirmed. */
    ReportSubmitted submit(ReportDraft draft, ReportContext context);
}
