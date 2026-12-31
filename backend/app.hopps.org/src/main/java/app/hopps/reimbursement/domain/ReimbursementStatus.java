package app.hopps.reimbursement.domain;

/**
 * Where the reimbursement of a privately paid receipt (Auslage) stands.
 */
public enum ReimbursementStatus {
    /** Waiting for the person responsible for the bommel, or someone who keeps the books, to pay it back. */
    OPEN,

    /** The money was paid back to the person who paid. */
    REIMBURSED,

    /** Will not be paid back; the reason is kept with it. */
    REJECTED
}
