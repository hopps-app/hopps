package app.hopps.chatbot.hoppler.shared.org;

/**
 * The organization (Verein) of a logged-in user, as returned by org's {@code GET /organization/my}. Only the fields
 * Hoppler needs; the rest of org's response is ignored.
 */
public record UserOrganization(Long id, String name, Boolean hopplerEnabled) {

    public UserOrganization(Long id, String name) {
        this(id, name, null);
    }

    /** The organization can switch Hoppler off; an answer without the field (an older org) counts as on. */
    public boolean offersHoppler() {
        return !Boolean.FALSE.equals(hopplerEnabled);
    }
}
