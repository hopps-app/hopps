package app.hopps.chatbot.hoppler.report.service;

import jakarta.ws.rs.BadRequestException;

/** The confirmed draft breaks a limit: title, description, e-mail address or number of screenshots. */
public class InvalidReportException extends BadRequestException {

    public InvalidReportException(String message) {
        super(message);
    }
}
