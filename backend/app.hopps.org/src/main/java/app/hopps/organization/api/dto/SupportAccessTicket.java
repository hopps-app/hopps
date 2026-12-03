package app.hopps.organization.api.dto;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

/**
 * What the admin frontend needs to open an organization in the member app, returned once the opening is recorded.
 */
@Schema(description = "An organization opened for support access, to be opened in the member app")
public record SupportAccessTicket(
        @Schema(description = "Slug of the organization; the member app opens it at /v/{slug}", examples = "buehnefrei-ev") String slug,
        @Schema(description = "Name of the organization", examples = "Theatervereine Bühnefrei e.V.") String name) {
}
