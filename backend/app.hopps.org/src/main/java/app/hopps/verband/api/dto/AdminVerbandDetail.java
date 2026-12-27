package app.hopps.verband.api.dto;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import java.time.Instant;
import java.util.List;

/** An association with everything the platform admin manages there. */
@Schema(description = "An association with its place in the tree, its managers and its organizations")
public record AdminVerbandDetail(
        @Schema(description = "Unique short name of the association", examples = "landesverband-beispiel") String slug,
        @Schema(description = "Name of the association", examples = "Landesverband Beispiel") String name,
        @Schema(description = "The association above it, or null for a top-level association", nullable = true) VerbandRef parent,
        @Schema(description = "The sub-associations directly below it, sorted by name") List<VerbandRef> unterverbaende,
        @Schema(description = "The people appointed as its managers, sorted by name; managers of the associations above it are not listed") List<VerbandManagerResponse> managers,
        @Schema(description = "The organizations that belong to it directly, sorted by name") List<AdminVerbandOrganization> organizations,
        @Schema(description = "When the association was created", examples = "2026-12-01T10:30:00Z") Instant createdAt) {
}
