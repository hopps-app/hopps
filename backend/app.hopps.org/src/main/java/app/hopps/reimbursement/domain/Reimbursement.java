package app.hopps.reimbursement.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

import java.time.Instant;
import java.time.LocalDate;

/**
 * The reimbursement of a receipt someone paid out of their own pocket (Auslage), stored on the document it belongs to.
 * A document takes part in the workflow while {@link #getStatus()} is set; a receipt that is not reimbursed through
 * hopps has no status.
 * <p>
 * The payee data (name, IBAN, e-mail address) is personal data of the person who paid. Only those who may decide on the
 * reimbursement see the IBAN and the address.
 */
@Embeddable
public class Reimbursement {

    @Enumerated(EnumType.STRING)
    @Column(name = "reimbursement_status", length = 32)
    private ReimbursementStatus status;

    /** Who gets the money back: the account holder of the IBAN. */
    @Column(name = "reimbursement_payee_name")
    private String payeeName;

    /** Normalized: no spaces, upper case, see {@link Iban}. */
    @Column(name = "reimbursement_iban", length = 34)
    private String iban;

    /** Where the payee is told about the decision; optional. */
    @Column(name = "reimbursement_email")
    private String email;

    /** The day the money was paid back. */
    @Column(name = "reimbursement_reimbursed_on")
    private LocalDate reimbursedOn;

    @Column(name = "reimbursement_decided_at")
    private Instant decidedAt;

    /** Display name of the member who reimbursed or rejected it. */
    @Column(name = "reimbursement_decided_by")
    private String decidedBy;

    @Column(name = "reimbursement_reject_reason", columnDefinition = "TEXT")
    private String rejectReason;

    public ReimbursementStatus getStatus() {
        return status;
    }

    public void setStatus(ReimbursementStatus status) {
        this.status = status;
    }

    public String getPayeeName() {
        return payeeName;
    }

    public void setPayeeName(String payeeName) {
        this.payeeName = payeeName;
    }

    public String getIban() {
        return iban;
    }

    public void setIban(String iban) {
        this.iban = iban;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public LocalDate getReimbursedOn() {
        return reimbursedOn;
    }

    public void setReimbursedOn(LocalDate reimbursedOn) {
        this.reimbursedOn = reimbursedOn;
    }

    public Instant getDecidedAt() {
        return decidedAt;
    }

    public void setDecidedAt(Instant decidedAt) {
        this.decidedAt = decidedAt;
    }

    public String getDecidedBy() {
        return decidedBy;
    }

    public void setDecidedBy(String decidedBy) {
        this.decidedBy = decidedBy;
    }

    public String getRejectReason() {
        return rejectReason;
    }

    public void setRejectReason(String rejectReason) {
        this.rejectReason = rejectReason;
    }

    /** Back to {@link ReimbursementStatus#OPEN}: the decision and its details are cleared, the payee data stays. */
    public void reopen() {
        status = ReimbursementStatus.OPEN;
        reimbursedOn = null;
        decidedAt = null;
        decidedBy = null;
        rejectReason = null;
    }
}
