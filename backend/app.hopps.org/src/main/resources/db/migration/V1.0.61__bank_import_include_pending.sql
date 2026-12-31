-- Whether the user asked to import movements the bank has only announced, instead of skipping them.
alter table BankImport
    add column includepending boolean not null default false;
