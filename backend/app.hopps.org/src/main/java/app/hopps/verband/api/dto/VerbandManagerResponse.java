package app.hopps.verband.api.dto;

import app.hopps.member.domain.Member;
import app.hopps.member.domain.MemberStatus;
import app.hopps.shared.domain.EmailAddress;
import app.hopps.verband.domain.VerbandManager;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

import java.util.Comparator;

/**
 * A manager of an association. Like an entry of an organization's member list: while the appointment is pending, the
 * entry shows the name the person was appointed under and the appointment's status, never what their account says, and
 * the email in lowercase. So the list reads the same whether or not the appointed person already had an account.
 */
@Schema(description = "A manager of an association")
public record VerbandManagerResponse(
        @Schema(description = "Member id, needed to remove the manager", examples = "15") Long id,
        @Schema(description = "First name; while the appointment is pending, the one the person was appointed under", examples = "Kim") String firstName,
        @Schema(description = "Last name; while the appointment is pending, the one the person was appointed under", examples = "Rakete") String lastName,
        @Schema(description = "Email address; in lowercase while the appointment is pending", examples = "kim.rakete@example.com") String email,
        @Schema(description = "How far the appointment got: INVITED or INVITATION_FAILED (the email did not go out) until the person first works in the association or an organization below it, ACTIVE afterwards", examples = "INVITED") MemberStatus status) {

    /** Order of the list: by last, then first name. */
    public static final Comparator<VerbandManagerResponse> BY_NAME = Comparator
            .comparing(VerbandManagerResponse::lastName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER))
            .thenComparing(VerbandManagerResponse::firstName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER));

    public static VerbandManagerResponse of(VerbandManager appointment) {
        Member member = appointment.getMember();
        boolean pending = appointment.getStatus() != MemberStatus.ACTIVE;
        return new VerbandManagerResponse(
                member.id,
                pending ? appointment.getInvitedFirstName() : member.getFirstName(),
                pending ? appointment.getInvitedLastName() : member.getLastName(),
                pending ? EmailAddress.normalize(member.getEmail()) : member.getEmail(),
                appointment.getStatus());
    }

    /** First and last name as the entry shows them, for lists that name managers only. */
    public String displayName() {
        return ((firstName == null ? "" : firstName.strip()) + " " + (lastName == null ? "" : lastName.strip()))
                .strip();
    }
}
