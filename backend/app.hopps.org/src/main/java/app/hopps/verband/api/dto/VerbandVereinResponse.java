package app.hopps.verband.api.dto;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import java.time.Instant;
import java.util.List;

/** An organization of an association, as listed in the association's overview. */
@Schema(description = "An organization of an association, as listed in the association's overview")
public record VerbandVereinResponse(
        @Schema(description = "Unique short name of the organization, used to open it (path prefix /v/{slug})", examples = "kg-nord") String slug,
        @Schema(description = "Name of the organization", examples = "KG Nord e.V.") String name,
        @Schema(description = "Names of the organization's admins (board), sorted; while an invitation is pending, the name it went out under", examples = "[\"Alex Muster\"]") List<String> admins,
        @Schema(description = "Most recent activity of the organization's members, or null if none was seen yet", examples = "2026-11-30T09:15:00Z", nullable = true) Instant lastActivityAt) {
}
