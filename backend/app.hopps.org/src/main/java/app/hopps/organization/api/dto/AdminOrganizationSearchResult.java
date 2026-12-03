package app.hopps.organization.api.dto;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import java.util.List;

/**
 * The first matches of a search for organizations, sorted by name, and how many organizations match in all, so the
 * search field can say that there are more than it shows.
 */
@Schema(description = "The first matches of an organization search and the number of all matches")
public record AdminOrganizationSearchResult(
        @Schema(description = "The first matching organizations, sorted by name") List<AdminOrganizationRef> organizations,
        @Schema(description = "How many organizations match in all", examples = "1284") long total) {
}
