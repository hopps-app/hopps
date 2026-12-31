-- Rows of a CSV import skipped because their amount is zero: notices of the bank, not movements.
alter table BankImport
    add column zerorows integer not null default 0;
