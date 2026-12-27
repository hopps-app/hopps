package app.hopps.chatbot.hoppler.report.service;

/** The confirmed draft breaks a limit: title, description, e-mail address or number of screenshots. */
public class InvalidReportException extends RuntimeException {

    public InvalidReportException(String message) {
        super(message);
    }
}
