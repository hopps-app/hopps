package app.hopps.chatbot.hoppler.report.domain;

/** Where the contact data of a report comes from. */
public enum ReportSource {
    /** The person was logged in: name, e-mail and Verein come from the token and from org. */
    LOGIN,
    /** The person was on the website and gave the contact data themselves, or none. */
    WEBSITE
}
