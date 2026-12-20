package app.hopps.chatbot.hoppler.shared.domain;

/**
 * Subject areas of hopps. The FAQ file, the intent router and the report writer use the same codes, so none of them can
 * invent a topic. Labels live in the frontends.
 */
public enum Topic {
    RECEIPTS, TRANSACTIONS, BANK_ACCOUNTS, CATEGORIES, BOMMEL, MEMBERS, LOGIN, REPORTS, SETUP, OTHER
}
