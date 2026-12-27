-- Hoppler: the FAQ lives in the database and is edited in the admin app. faq.yaml is imported once as the starting set.
-- Entries are never deleted, a withdrawn entry is only switched off, so the history always has an entry to point at.

create table faq_entry
(
    id         varchar(100) primary key,
    topic      varchar(32)  not null,
    question   text         not null,
    variants   jsonb        not null default '[]',
    -- empty means all channels
    channels   jsonb        not null default '[]',
    answer_de  text         not null,
    answer_en  text,
    active     boolean      not null default true,
    created_at timestamptz  not null,
    updated_at timestamptz  not null,
    updated_by varchar(255) not null
);

create index idx_faq_entry_active on faq_entry (active);

create table faq_entry_change
(
    id           bigserial primary key,
    entry_id     varchar(100) not null references faq_entry (id),
    action       varchar(16)  not null check (action in ('IMPORT', 'CREATE', 'UPDATE', 'WITHDRAW', 'RESTORE')),
    changed_by   varchar(255) not null,
    changed_at   timestamptz  not null,
    -- the entry before and after the change as JSON, null where there was none
    before_state jsonb,
    after_state  jsonb
);

create index idx_faq_entry_change_entry on faq_entry_change (entry_id, changed_at);
