package app.hopps.verband.api.dto;

import app.hopps.member.domain.Member;
import app.hopps.shared.domain.EmailAddress;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/** A person to appoint as a manager of an association. */
@Schema(description = "A person to appoint as a manager of an association")
public record NewManagerInput(
        @Schema(description = "First name", examples = "Kim") String firstName,
        @Schema(description = "Last name", examples = "Rakete") String lastName,
        @Schema(description = "Email address; an account with this address is reused", examples = "kim.rakete@example.com") String email) {

    /** The person as entered, with the address lowercased like the identity providers store it. */
    public Member toMember() {
        Member member = new Member();
        member.setFirstName(trimToNull(firstName));
        member.setLastName(trimToNull(lastName));
        member.setEmail(EmailAddress.normalize(email));
        return member;
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
