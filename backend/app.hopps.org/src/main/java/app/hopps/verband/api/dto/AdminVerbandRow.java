package app.hopps.verband.api.dto;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import java.time.Instant;

/** One association in the platform admin's list. */
@Schema(description = "One association in the platform admin's list")
public record AdminVerbandRow(
        @Schema(description = "Unique short name of the association", examples = "bezirk-nord") String slug,
        @Schema(description = "Name of the association", examples = "Bezirk Nord") String name,
        @Schema(description = "Slug of the association above it, or null for a top-level association", examples = "landesverband-beispiel", nullable = true) String parentSlug,
        @Schema(description = "How many organizations belong to it directly", examples = "3") long organizationCount,
        @Schema(description = "How many people are appointed as its managers (those of the associations above it not counted)", examples = "1") long managerCount,
        @Schema(description = "When the association was created", examples = "2026-12-01T10:30:00Z") Instant createdAt) {
}
