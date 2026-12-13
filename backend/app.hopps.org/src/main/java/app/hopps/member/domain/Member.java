package app.hopps.member.domain;

import app.hopps.organization.domain.Organization;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.quarkus.hibernate.orm.panache.PanacheEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Transient;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Entity
@Schema(name = "Member", description = "An example of a Hopps Member")
public class Member extends PanacheEntity {

    @NotBlank
    @Schema(examples = "Kim", description = "First Name of the Member")
    private String firstName;

    @NotBlank
    @Schema(examples = "Rakete", description = "Last Name of the Member")
    private String lastName;

    @NotBlank
    @Email
    @Schema(examples = "kim.rakete@exemple.com")
    private String email;

    /**
     * The office the person holds in the association (Vereinsfunktion), e.g. "1. Vorsitzende" or "Kassenwart". Free
     * text and optional — it is descriptive only and carries no permissions. Not to be confused with the Keycloak role
     * that governs what a user may do.
     */
    @Size(max = 255)
    @Schema(examples = "Kassenwart", description = "Office held in the association, free text and optional")
    private String position;

    /** Phone number the member entered on their profile; optional. */
    @Column(name = "phone_number", length = 40)
    @Size(max = 40)
    @Pattern(regexp = "[0-9+()/. -]*", message = "may only contain digits, spaces and + ( ) / . -")
    @Schema(examples = "+49 170 1234567", description = "Phone number, optional")
    private String phoneNumber;

    /**
     * The stable, immutable Keycloak user id (the JWT {@code sub} claim). This is the canonical link between a Keycloak
     * identity and this member. Unlike the email, it never changes when the user updates their profile. Nullable
     * because a member is validated before the Keycloak user is provisioned.
     */
    @JsonIgnore
    @Column(name = "keycloak_id", unique = true)
    private String keycloakId;

    /**
     * Whether this person can log in, and how far their invitation got. Derived state as far as clients are concerned:
     * it is set when the Keycloak account is provisioned, never by the caller, hence read-only in the API.
     */
    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    @Schema(description = "Whether the member can log in, and how far their invitation got", examples = "INVITED")
    private MemberStatus status = MemberStatus.NO_ACCESS;

    @OneToMany(mappedBy = "member", cascade = { CascadeType.PERSIST,
            CascadeType.MERGE }, orphanRemoval = true, fetch = FetchType.LAZY)
    @Schema(hidden = true)
    private List<MemberOrganization> organizationMemberships = new ArrayList<>();

    /**
     * The organization this member last selected, used when a request does not name one. Only a preference: the
     * resolver ignores it once the membership is gone or the organization is deleted.
     */
    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "last_organization_id")
    private Organization lastOrganization;

    /**
     * Last time this member made an authenticated request, stamped (throttled) by {@code LastSeenFilter}.
     */
    @JsonIgnore
    @Column(name = "last_seen_at")
    private Instant lastSeenAt;

    /**
     * Whether hopps created this person's identity provider account (an invitation, or the founder's registration),
     * rather than linking one that existed already. Only such an account is ever deleted by hopps.
     */
    @JsonIgnore
    @Column(name = "account_created_by_hopps", nullable = false)
    private boolean accountCreatedByHopps;

    /**
     * One-time link in which an invited person sets their own password, for the inviting admin to pass on. Only set in
     * the response to inviting a new account, only when the identity provider could not email the invitation itself
     * (Authentik without a mail server), and only on an installation with a single organization: with several, the link
     * could let one organization's admin log in as a person of another. Never persisted: it is a credential for the new
     * account.
     */
    @Transient
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    @Schema(description = "One-time link in which the invited person sets their password, to be passed on by the "
            + "inviting admin. Only present right after inviting a new account whose invitation email could not "
            + "be sent, and only on an installation with a single organization (tenancy mode single).")
    private String setupLink;

    @JsonIgnore
    public Collection<Organization> getOrganizations() {
        return getMemberships().stream()
                .map(MemberOrganization::getOrganization)
                .toList();
    }

    /**
     * This member's memberships, each with the organization and the role held there; read-only. An expired invitation
     * ({@link MemberStatus#EXPIRED}) is no membership and gives no access, so it is not among them, see
     * {@link #listedIn(Organization)}.
     */
    @JsonIgnore
    public List<MemberOrganization> getMemberships() {
        return organizationMemberships.stream()
                .filter(membership -> !membership.isExpired())
                .toList();
    }

    /** The role this member holds in the given organization, if they belong to it. */
    @JsonIgnore
    public Optional<Role> getRole(Organization organization) {
        return membershipIn(organization).map(MemberOrganization::getRole);
    }

    /**
     * This member's membership in the given organization, which carries their role and invitation status there, if they
     * belong to it.
     */
    public Optional<MemberOrganization> membershipIn(Organization organization) {
        return listedIn(organization).filter(membership -> !membership.isExpired());
    }

    /**
     * This member's entry in the member list of the given organization: their membership, or their expired invitation
     * ({@link MemberStatus#EXPIRED}), which is listed but gives no access.
     */
    public Optional<MemberOrganization> listedIn(Organization organization) {
        return organizationMemberships.stream()
                .filter(link -> Objects.equals(link.getOrganization().getId(), organization.getId()))
                .findFirst();
    }

    /**
     * Makes this member a member of the given organization with the given role. The membership is
     * {@link MemberStatus#ACTIVE}; an invitation sets its own status and name on the returned membership.
     *
     * @return the new membership
     */
    public MemberOrganization addOrganization(Organization organization, Role role) {
        MemberOrganization membership = new MemberOrganization(this, organization, role);
        organizationMemberships.add(membership);
        return membership;
    }

    /** Changes the role this member holds in the given organization; does nothing if they do not belong to it. */
    public void changeRole(Organization organization, Role newRole) {
        membershipIn(organization).ifPresent(membership -> membership.setRole(newRole));
    }

    /**
     * Ends this member's membership (and role) in the given organization, or takes their expired invitation off its
     * member list; deleted via {@code orphanRemoval}.
     */
    public void removeOrganization(Organization organization) {
        organizationMemberships.removeIf(link -> Objects.equals(link.getOrganization().getId(), organization.getId()));
    }

    public void setFirstName(String firstName) {
        this.firstName = firstName;
    }

    public String getFirstName() {
        return firstName;
    }

    public void setLastName(String lastName) {
        this.lastName = lastName;
    }

    public String getLastName() {
        return lastName;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getEmail() {
        return email;
    }

    public void setPosition(String position) {
        this.position = position;
    }

    public String getPosition() {
        return position;
    }

    public void setPhoneNumber(String phoneNumber) {
        this.phoneNumber = phoneNumber;
    }

    public String getPhoneNumber() {
        return phoneNumber;
    }

    public void setKeycloakId(String keycloakId) {
        this.keycloakId = keycloakId;
    }

    public String getKeycloakId() {
        return keycloakId;
    }

    public Organization getLastOrganization() {
        return lastOrganization;
    }

    public void setLastOrganization(Organization lastOrganization) {
        this.lastOrganization = lastOrganization;
    }

    public boolean isAccountCreatedByHopps() {
        return accountCreatedByHopps;
    }

    public void setAccountCreatedByHopps(boolean accountCreatedByHopps) {
        this.accountCreatedByHopps = accountCreatedByHopps;
    }

    public Instant getLastSeenAt() {
        return lastSeenAt;
    }

    public void setLastSeenAt(Instant lastSeenAt) {
        this.lastSeenAt = lastSeenAt;
    }

    public void setStatus(MemberStatus status) {
        this.status = status;
    }

    public MemberStatus getStatus() {
        return status;
    }

    public void setSetupLink(String setupLink) {
        this.setupLink = setupLink;
    }

    public String getSetupLink() {
        return setupLink;
    }
}
