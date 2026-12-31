-- Rows of a CSV import skipped because the bank had only announced the movement ("Umsatz vorgemerkt"), not booked it yet.
alter table BankImport
    add column pendingrows integer not null default 0;
