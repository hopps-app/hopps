package app.hopps.chatbot.hoppler.faq.domain;

/** What happened to a FAQ entry. */
public enum FaqAction {
    /** Taken over from faq.yaml. */
    IMPORT,
    CREATE,
    UPDATE,
    /** Switched off, the entry stays for the history. */
    WITHDRAW,
    RESTORE
}
