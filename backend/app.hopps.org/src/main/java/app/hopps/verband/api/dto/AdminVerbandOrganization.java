package app.hopps.verband.api.dto;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import java.util.List;

/** An organization that belongs to an association, as the platform admin sees it. */
@Schema(description = "An organization that belongs to an association")
public record AdminVerbandOrganization(
        @Schema(description = "Organization id, as in /admin/organizations", examples = "3") Long id,
        @Schema(description = "Unique short name of the organization", examples = "kaeltekrieger") String slug,
        @Schema(description = "Name of the organization", examples = "Eishockeyclub Kältekrieger e.V.") String name,
        @Schema(description = "The members who work in the organization (their membership is active), sorted by name: those who can become its owner when it leaves the association") List<AdminVerbandMember> ownerCandidates) {
}
