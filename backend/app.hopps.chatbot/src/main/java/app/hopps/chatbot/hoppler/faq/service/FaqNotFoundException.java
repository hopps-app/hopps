package app.hopps.chatbot.hoppler.faq.service;

/** There is no FAQ entry with this id. */
public class FaqNotFoundException extends RuntimeException {

    public FaqNotFoundException(String id) {
        super("No FAQ entry " + id);
    }
}
