package app.hopps.member.domain;

import app.hopps.organization.domain.Organization;
import io.quarkus.hibernate.orm.panache.PanacheEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * A member's membership in an organization ({@code member_verein}), and the {@link Role} that comes with it.
 * {@link Member} owns this side of the relationship, so persisting a member is what writes new rows.
 * <p>
 * The role is organization-wide for now.
 * <p>
 * Each membership has its own {@link MemberStatus}: an invitation stays {@link MemberStatus#INVITED} (or
 * {@link MemberStatus#INVITATION_FAILED}) until the person works in exactly this organization for the first time. Until
 * then the member list shows the name the person was invited under, not the one on their account, so the list never
 * tells whether the invited person already had an account.
 */
@Entity
@Table(name = "member_verein")
public class MemberOrganization extends PanacheEntity {

    /**
     * Eager on purpose: {@link app.hopps.organization.domain.Organization#getMembers()} derives the organization's
     * members from these rows and is serialized into API responses, so the members have to be real entities rather than
     * proxies by the time the session closes. With the {@code @ManyToMany} this replaced, initializing the collection
     * loaded the members outright; keeping that means loading them with the membership.
     */
    @ManyToOne(optional = false)
    @JoinColumn(name = "member_id")
    private Member member;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "organizations_id")
    private Organization organization;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private Role role;

    /**
     * {@link MemberStatus#ACTIVE} unless set otherwise: a membership created for someone who acts in the organization
     * right away (the founder). Invitations set the invitation's status.
     */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private MemberStatus status = MemberStatus.ACTIVE;

    /** First name the person was invited under; shown instead of the account's while the invitation is pending. */
    @Column(name = "invited_first_name")
    private String invitedFirstName;

    /** Last name the person was invited under; shown instead of the account's while the invitation is pending. */
    @Column(name = "invited_last_name")
    private String invitedLastName;

    /**
     * Whether the invitation behind this membership created the person's identity provider account. Only then, while
     * the account is unused and this is the person's only membership, may correcting the address move the person and
     * their account to the new address; any other person keeps their account.
     */
    @Column(name = "created_by_invitation", nullable = false)
    private boolean createdByInvitation;

    /**
     * When the invitation behind this membership was last sent; the retention period of invitations counts from here.
     * Null for a membership that was never an invitation (the founder's).
     */
    @Column(name = "invited_at")
    private Instant invitedAt;

    /**
     * Whether the role comes from a group at the identity provider (Authentik group mapping). hopps then keeps it in
     * line with the person's groups on login, and it cannot be changed or removed in hopps.
     */
    @Column(name = "role_from_identity_provider", nullable = false)
    private boolean roleFromIdentityProvider;

    protected MemberOrganization() {
        // for JPA
    }

    public MemberOrganization(Member member, Organization organization, Role role) {
        this.member = member;
        this.organization = organization;
        this.role = role;
    }

    public Member getMember() {
        return member;
    }

    public Organization getOrganization() {
        return organization;
    }

    public void setRole(Role role) {
        this.role = role;
    }

    public Role getRole() {
        return role;
    }

    public MemberStatus getStatus() {
        return status;
    }

    public void setStatus(MemberStatus status) {
        this.status = status;
    }

    public String getInvitedFirstName() {
        return invitedFirstName;
    }

    public void setInvitedFirstName(String invitedFirstName) {
        this.invitedFirstName = invitedFirstName;
    }

    public String getInvitedLastName() {
        return invitedLastName;
    }

    public void setInvitedLastName(String invitedLastName) {
        this.invitedLastName = invitedLastName;
    }

    public boolean isCreatedByInvitation() {
        return createdByInvitation;
    }

    public void setCreatedByInvitation(boolean createdByInvitation) {
        this.createdByInvitation = createdByInvitation;
    }

    public Instant getInvitedAt() {
        return invitedAt;
    }

    public void setInvitedAt(Instant invitedAt) {
        this.invitedAt = invitedAt;
    }

    public boolean isRoleFromIdentityProvider() {
        return roleFromIdentityProvider;
    }

    public void setRoleFromIdentityProvider(boolean roleFromIdentityProvider) {
        this.roleFromIdentityProvider = roleFromIdentityProvider;
    }
}
