package app.hopps.verband.domain;

import app.hopps.member.domain.Member;
import app.hopps.member.domain.MemberStatus;
import io.quarkus.hibernate.orm.panache.PanacheEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * A person who manages an association ({@code verband_manager}). Managers need no membership in the organizations below
 * the association: they act there with the owner's permissions (see {@code VerbandAccess}).
 * <p>
 * Like a membership ({@link app.hopps.member.domain.MemberOrganization}), the appointment has its own
 * {@link MemberStatus} and the name the person was invited under, shown while the invitation is pending.
 */
@Entity
@Table(name = "verband_manager")
public class VerbandManager extends PanacheEntity {

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "verband_id")
    private Verband verband;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "member_id")
    private Member member;

    /** {@link MemberStatus#ACTIVE} unless set otherwise; an invitation sets the invitation's status. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private MemberStatus status = MemberStatus.ACTIVE;

    @Column(name = "invited_first_name")
    private String invitedFirstName;

    @Column(name = "invited_last_name")
    private String invitedLastName;

    /** Whether the invitation behind this appointment created the person's identity provider account. */
    @Column(name = "created_by_invitation", nullable = false)
    private boolean createdByInvitation;

    protected VerbandManager() {
        // for JPA
    }

    public VerbandManager(Verband verband, Member member) {
        this.verband = verband;
        this.member = member;
    }

    public Verband getVerband() {
        return verband;
    }

    public Member getMember() {
        return member;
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
}
