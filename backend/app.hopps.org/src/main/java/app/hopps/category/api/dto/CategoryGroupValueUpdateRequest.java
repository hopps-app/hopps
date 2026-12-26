package app.hopps.category.api.dto;

import jakarta.validation.constraints.Size;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

@Schema(name = "CategoryGroupValueUpdateRequest", description = "A category's position in the hierarchy and its settings")
public record CategoryGroupValueUpdateRequest(
        @Schema(description = "Id of the top-level value to move this one under, or null for the top level") Long parentId,
        @Schema(description = "Whether transactions can carry this value") boolean bookable,
        @Schema(description = "Whether this value is hidden from the pickers for new bookings") boolean hidden,
        @Schema(description = "A new name for the value; null keeps the name. Draft transactions that carry it follow the rename") @Size(max = 255) String value) {
}
