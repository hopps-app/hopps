package app.hopps.bankimport.domain;

/**
 * What kind of account a {@link BankAccount} is. It decides how the account is identified and which imports fit it.
 */
public enum BankAccountType {
    /** An ordinary bank account, optionally identified by its IBAN. Imports CSV (via a schema) and MT940 statements. */
    BANK,
    /** A PayPal account, identified by the PayPal login email. Has no IBAN and imports the PayPal activity CSV. */
    PAYPAL,
    /**
     * A Pleo card account, imported from Pleo's expense export. Each expense becomes a movement with a ready draft
     * booking, its receipt and its category. Has no IBAN.
     */
    PLEO
}
