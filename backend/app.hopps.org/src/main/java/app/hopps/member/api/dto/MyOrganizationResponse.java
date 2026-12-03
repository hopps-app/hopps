package app.hopps.member.api.dto;

import app.hopps.member.domain.Role;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/**
 * An organization the current user may act in, with their role there, or, without a membership, the association through
 * which they manage it.
 */
@Schema(description = "An organization the current user may act in")
public record MyOrganizationResponse(
        @Schema(description = "Unique slug of the organization, named in the path prefix /v/{slug} to act in it", examples = "buehnefrei-ev") String slug,
        @Schema(description = "Name of the organization", examples = "Theatervereine Bühnefrei e.V.") String name,
        @Schema(description = "The user's role in the organization; null if they are no member there and act in it as a manager of its association (see viaVerband)", examples = "VIEWER", nullable = true) Role role,
        @Schema(description = "Whether this request acts in this organization") boolean current,
        @Schema(description = "Slug of the association the organization belongs to, if the user acts in it as a manager of that association (or of one above it) without being a member; null for a membership", examples = "bezirk-nord", nullable = true) String viaVerband) {
}
