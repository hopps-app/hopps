-- Pleo card accounts: imported from Pleo's expense export, with receipts and categories. A Pleo account has neither an
-- IBAN nor a PayPal email. The IBAN also becomes optional for ordinary bank accounts: it is no longer needed to import.
-- accountType (varchar(16), default 'BANK') and the nullable iban come from V1.0.42.
alter table BankAccount drop constraint CK_bankaccount_identifier;
alter table BankAccount add constraint CK_bankaccount_identifier check (
    accountType in ('BANK', 'PLEO') or (accountType = 'PAYPAL' and paypalEmail is not null));

-- The category group the last Pleo import filled from the export's "Category" column; offered again next time.
alter table BankAccount
    add column categorygroup_id bigint references category_group on delete set null;
