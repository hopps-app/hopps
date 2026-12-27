package app.hopps.verband.api.dto;

import app.hopps.verband.domain.Verband;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/** An association, named by its slug and name. */
@Schema(description = "An association, named by its slug and name")
public record VerbandRef(
        @Schema(description = "Unique short name of the association", examples = "landesverband-beispiel") String slug,
        @Schema(description = "Name of the association", examples = "Landesverband Beispiel") String name) {

    public static VerbandRef of(Verband verband) {
        return new VerbandRef(verband.getSlug(), verband.getName());
    }
}
