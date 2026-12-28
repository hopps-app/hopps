package app.hopps.report.domain;

/**
 * Subject areas of hopps. The chatbot service uses the same codes, so no part can invent a topic. Labels live in the
 * frontends.
 */
public enum Topic {
    RECEIPTS, TRANSACTIONS, BANK_ACCOUNTS, CATEGORIES, BOMMEL, MEMBERS, LOGIN, REPORTS, SETUP, OTHER
}
