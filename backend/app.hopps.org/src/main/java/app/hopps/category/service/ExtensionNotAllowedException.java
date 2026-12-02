package app.hopps.category.service;

import app.hopps.category.domain.ExtensionRule;
import jakarta.ws.rs.ClientErrorException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.Map;

/**
 * An addition to a preset category group that its {@link ExtensionRule} does not allow, such as an own top-level value
 * under {@link ExtensionRule#CHILDREN_ONLY}. Answered as 409 Conflict with the stable code {@link #CODE}.
 */
public class ExtensionNotAllowedException extends ClientErrorException {

    public static final String CODE = "EXTENSION_NOT_ALLOWED";

    public ExtensionNotAllowedException(ExtensionRule rule) {
        this(rule, message(rule));
    }

    private ExtensionNotAllowedException(ExtensionRule rule, String message) {
        super(message,
                Response.status(Response.Status.CONFLICT)
                        .type(MediaType.APPLICATION_JSON)
                        .entity(Map.of("code", CODE, "message", message, "extensionRule", rule.name()))
                        .build());
    }

    private static String message(ExtensionRule rule) {
        return rule == ExtensionRule.NONE
                ? "Nothing may be added to this preset category group"
                : "Only subcategories, no top-level categories, may be added to this preset category group";
    }
}
