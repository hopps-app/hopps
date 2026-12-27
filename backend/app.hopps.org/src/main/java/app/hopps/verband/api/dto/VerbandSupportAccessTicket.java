package app.hopps.verband.api.dto;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

/**
 * What the admin frontend needs to open an association in the member app, returned once the opening is recorded.
 */
@Schema(description = "An association opened for support access, to be opened in the member app")
public record VerbandSupportAccessTicket(
        @Schema(description = "Slug of the association; the member app opens it at /verband/{slug}", examples = "landesverband-beispiel") String slug,
        @Schema(description = "Name of the association", examples = "Landesverband Beispiel") String name) {
}
