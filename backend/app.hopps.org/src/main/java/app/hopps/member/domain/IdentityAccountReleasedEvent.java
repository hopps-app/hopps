package app.hopps.member.domain;

/**
 * Fired when a person whose identity provider account hopps created is deleted. {@code IdentityAccountCleanup} deletes
 * the account once the transaction has committed.
 *
 * @param identityId
 *            the identity provider's user id ({@link Member#getKeycloakId()})
 * @param onlyIfUnused
 *            whether the account goes only if it was never used: the person never worked in hopps, so a password they
 *            set may serve other applications at the identity provider
 */
public record IdentityAccountReleasedEvent(String identityId, boolean onlyIfUnused) {
}
