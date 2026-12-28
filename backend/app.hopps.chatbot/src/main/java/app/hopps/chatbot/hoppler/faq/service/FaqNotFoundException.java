package app.hopps.chatbot.hoppler.faq.service;

import jakarta.ws.rs.NotFoundException;

/** There is no FAQ entry with this id. */
public class FaqNotFoundException extends NotFoundException {

    public FaqNotFoundException(String id) {
        super("No FAQ entry " + id);
    }
}
