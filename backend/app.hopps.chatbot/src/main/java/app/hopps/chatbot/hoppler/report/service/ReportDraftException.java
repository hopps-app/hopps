package app.hopps.chatbot.hoppler.report.service;

/** The model did not return a usable draft, also not at the second try. The widget then offers the plain form. */
public class ReportDraftException extends RuntimeException {

    public ReportDraftException(String message) {
        super(message);
    }
}
