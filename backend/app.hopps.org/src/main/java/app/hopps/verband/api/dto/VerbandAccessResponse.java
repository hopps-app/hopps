package app.hopps.verband.api.dto;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import java.util.List;

/** Who reaches an organization through its association, as shown to its members. */
@Schema(description = "The association an organization belongs to and the managers who reach the organization through it")
public record VerbandAccessResponse(
        @Schema(description = "The association the organization belongs to, or null if it belongs to none", nullable = true) VerbandRef verband,
        @Schema(description = "Names of the managers of that association and of the associations above it, sorted; they act as the organization's owners without being members", examples = "[\"Mara Muster\"]") List<String> managers) {

    public static final VerbandAccessResponse NONE = new VerbandAccessResponse(null, List.of());
}
