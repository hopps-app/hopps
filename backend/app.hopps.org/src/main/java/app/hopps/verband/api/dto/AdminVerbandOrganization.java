package app.hopps.verband.api.dto;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

/** An organization that belongs to an association, as the platform admin sees it. */
@Schema(description = "An organization that belongs to an association")
public record AdminVerbandOrganization(
        @Schema(description = "Organization id, as in /admin/organizations", examples = "3") Long id,
        @Schema(description = "Unique short name of the organization", examples = "kaeltekrieger") String slug,
        @Schema(description = "Name of the organization", examples = "Eishockeyclub Kältekrieger e.V.") String name) {
}
