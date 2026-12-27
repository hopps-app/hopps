package app.hopps.organization.api.dto;

import app.hopps.organization.domain.Organization;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/** An organization as the platform admin picks it from a search: its id, name and slug. */
@Schema(description = "An organization named by its id, name and slug")
public record AdminOrganizationRef(
        @Schema(description = "Organization id", examples = "42") Long id,
        @Schema(description = "Organization name", examples = "Raketenfreunde e.V.") String name,
        @Schema(description = "URL-safe unique slug", examples = "raketen-freunde") String slug) {

    public static AdminOrganizationRef of(Organization organization) {
        return new AdminOrganizationRef(organization.getId(), organization.getName(), organization.getSlug());
    }
}
