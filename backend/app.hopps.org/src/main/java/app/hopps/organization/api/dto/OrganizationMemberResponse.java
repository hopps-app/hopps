package app.hopps.organization.api.dto;

import app.hopps.member.domain.Member;
import app.hopps.member.domain.MemberOrganization;
import app.hopps.member.domain.MemberStatus;
import app.hopps.member.domain.Role;
import app.hopps.organization.domain.Organization;
import app.hopps.shared.domain.EmailAddress;
import com.fasterxml.jackson.annotation.JsonInclude;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Entry of the member list: the member's contact data, invitation status and role in the organization.
 * <p>
 * Status and name come from the membership: while the invitation to this organization is pending, the entry shows the
 * name the person was invited under and the invitation's status, never what their account says, and neither their phone
 * number nor their position. The email is shown in lowercase, as invitations store it, even if an older account keeps
 * it with capitals. So the list reads the same whether or not the invited person already had an account.
 */
@Schema(description = "A member of the current user's organization, with their role in it")
public record OrganizationMemberResponse(
        @Schema(description = "Member id, needed to remove the member or change their role", examples = "15") Long id,
        @Schema(description = "First name; while the invitation is pending, the one the member was invited under", examples = "Kim") String firstName,
        @Schema(description = "Last name; while the invitation is pending, the one the member was invited under", examples = "Rakete") String lastName,
        @Schema(description = "Email address; in lowercase while the invitation is pending", examples = "kim.rakete@example.com") String email,
        @Schema(description = "Free-text office from older invitations; no longer asked for. Not shown while the invitation is pending", examples = "Kassenwart") String position,
        @Schema(description = "Phone number the member entered on their profile. Not shown while the invitation is pending", examples = "+49 170 1234567") String phoneNumber,
        @Schema(description = "How far the invitation to this organization got, ACTIVE once the member has worked in it", examples = "INVITED") MemberStatus status,
        @Schema(description = "The member's role in the organization", examples = "ADMIN") Role role,
        @Schema(description = "Whether the role comes from a group at the identity provider (Authentik role groups). Such a role "
                + "follows the person's groups there and can be neither changed nor removed in hopps.", examples = "false") boolean roleFromIdentityProvider,
        @JsonInclude(JsonInclude.Include.NON_NULL) @Schema(description = "One-time link in which the invited person sets their password, to be passed on by the "
                + "inviting admin. Only present right after inviting a new account whose invitation email could not "
                + "be sent, and only on an installation with a single organization (tenancy mode single).") String setupLink) {

    /** Order of the roles in the member list: owner, board, treasurer, reader, auditor. */
    private static final List<Role> ROLE_ORDER = List.of(Role.OWNER, Role.ADMIN, Role.TREASURER, Role.VIEWER,
            Role.AUDITOR);

    /** Order of the member list: by {@link #ROLE_ORDER}, then by last and first name. */
    public static final Comparator<OrganizationMemberResponse> BY_ROLE_THEN_NAME = Comparator
            .comparing(OrganizationMemberResponse::role,
                    Comparator.nullsLast(Comparator.comparingInt(ROLE_ORDER::indexOf)))
            .thenComparing(OrganizationMemberResponse::lastName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER))
            .thenComparing(OrganizationMemberResponse::firstName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER));

    public static OrganizationMemberResponse of(Member member, Organization organization) {
        Optional<MemberOrganization> membership = member.membershipIn(organization);
        MemberStatus status = membership.map(MemberOrganization::getStatus).orElse(member.getStatus());
        Optional<MemberOrganization> pending = membership.filter(m -> m.getStatus() != MemberStatus.ACTIVE);
        return new OrganizationMemberResponse(
                member.id,
                pending.map(MemberOrganization::getInvitedFirstName).orElse(member.getFirstName()),
                pending.map(MemberOrganization::getInvitedLastName).orElse(member.getLastName()),
                pending.isPresent() ? EmailAddress.normalize(member.getEmail()) : member.getEmail(),
                pending.isPresent() ? null : member.getPosition(),
                pending.isPresent() ? null : member.getPhoneNumber(),
                status,
                membership.map(MemberOrganization::getRole).orElse(null),
                membership.map(MemberOrganization::isRoleFromIdentityProvider).orElse(false),
                member.getSetupLink());
    }

}
