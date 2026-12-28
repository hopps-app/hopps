-- Hoppler: one vector per phrase of a FAQ entry (its question and each variant), so a search compares a typed question
-- with every way of asking and takes the best one (ADR 0008). The table is an index: the entry stays the source.
-- Where the app user may not create extensions (hopps.cloud), a superuser creates "vector" once per database before
-- this runs; "if not exists" then does nothing.
create extension if not exists vector;

create table faq_phrase
(
    id        bigserial primary key,
    entry_id  varchar(100) not null references faq_entry (id) on delete cascade,
    position  integer      not null,
    text      text         not null,
    embedding vector(384)  not null,
    unique (entry_id, position)
);
