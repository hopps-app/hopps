package app.hopps.verband.api.dto;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

/** An active member of an organization, who can become its owner when it leaves its association. */
@Schema(description = "An active member of an organization, who can become its owner when it leaves its association")
public record AdminVerbandMember(
        @Schema(description = "Member id, to pass as newOwnerMemberId", examples = "10") Long id,
        @Schema(description = "First name", examples = "Kim") String firstName,
        @Schema(description = "Last name", examples = "Rakete") String lastName,
        @Schema(description = "Email address", examples = "kim.rakete@example.com") String email) {
}
