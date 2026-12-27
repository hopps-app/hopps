package app.hopps.verband.api.dto;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import java.util.List;

/** The start page of an association for its managers. */
@Schema(description = "An association with the association above it, its sub-associations and its organizations")
public record VerbandOverviewResponse(
        @Schema(description = "Unique short name of the association", examples = "landesverband-beispiel") String slug,
        @Schema(description = "Name of the association", examples = "Landesverband Beispiel") String name,
        @Schema(description = "The association above it, or null for a top-level association", nullable = true) VerbandRef parent,
        @Schema(description = "The sub-associations directly below it, sorted by name") List<VerbandRef> unterverbaende,
        @Schema(description = "The organizations that belong to it directly, sorted by name; those of sub-associations are listed there") List<VerbandVereinResponse> vereine,
        @Schema(description = "Whether the current user may manage the association: create organizations and sub-associations, appoint and remove managers. Always true for now, as only managers and platform admins see an association.", examples = "true") boolean canManage,
        @Schema(description = "Whether the current user sees the association through support access: as a platform admin (realm role admin) who does not manage it themselves. The member app shows this as a banner.", examples = "false") boolean supportAccess) {
}
