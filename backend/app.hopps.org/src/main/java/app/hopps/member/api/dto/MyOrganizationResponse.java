package app.hopps.member.api.dto;

import app.hopps.member.domain.Role;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/**
 * An organization the current user may act in, with their role there.
 */
@Schema(description = "An organization the current user may act in")
public record MyOrganizationResponse(
        @Schema(description = "Unique slug of the organization, named in the path prefix /v/{slug} to act in it", examples = "buehnefrei-ev") String slug,
        @Schema(description = "Name of the organization", examples = "Theatervereine Bühnefrei e.V.") String name,
        @Schema(description = "The user's role in the organization", examples = "VIEWER") Role role,
        @Schema(description = "Whether this request acts in this organization") boolean current) {
}
