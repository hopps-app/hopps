-- Hoppler: reports to the team (bug, feature request, complaint, forwarded question), their screenshots and history.
-- The answer columns for forwarded questions follow in V1.0.3.

create extension if not exists pg_trgm;

-- Report mode adds two kinds of answers: a follow-up question and the draft of a report
alter table chat_message drop constraint chat_message_kind_check;
alter table chat_message add constraint chat_message_kind_check
    check (kind in ('FAQ', 'EXPLAIN', 'UNKNOWN', 'REPORT_QUESTION', 'REPORT_DRAFT'));

create table report
(
    id                uuid primary key,
    type              varchar(16)  not null check (type in ('BUG', 'FEATURE', 'COMPLAINT', 'QUESTION')),
    topic             varchar(32)  not null,
    title             varchar(255) not null,
    description       text         not null,
    status            varchar(16)  not null check (status in ('NEW', 'IN_PROGRESS', 'DONE')),
    source            varchar(16)  not null check (source in ('LOGIN', 'WEBSITE')),
    reporter_name     varchar(255),
    reporter_org_name varchar(255),
    reporter_org_id   bigint,
    reporter_email    varchar(255),
    user_sub          varchar(255),
    -- set null when the transcript is deleted by the retention job
    conversation_id   uuid references conversation (id) on delete set null,
    client_meta       jsonb,
    created_at        timestamptz  not null,
    updated_at        timestamptz  not null,
    done_at           timestamptz
);

create index idx_report_type_topic on report (type, topic);
create index idx_report_status on report (status);
create index idx_report_created_at on report (created_at);
create index idx_report_org_name_trgm on report using gin (reporter_org_name gin_trgm_ops);

create table report_attachment
(
    id              uuid primary key,
    -- null until the report is written; screenshots belong to the conversation first
    report_id       uuid references report (id) on delete cascade,
    conversation_id uuid         not null references conversation (id) on delete cascade,
    storage_key     varchar(255) not null,
    content_type    varchar(64)  not null,
    size_bytes      bigint       not null,
    width           int          not null,
    height          int          not null,
    -- user_sub, or the conversation id for an anonymous upload
    uploaded_by     varchar(255) not null,
    created_at      timestamptz  not null
);

create index idx_report_attachment_report on report_attachment (report_id);
create index idx_report_attachment_conversation on report_attachment (conversation_id);

create table report_status_change
(
    id          bigserial primary key,
    report_id   uuid         not null references report (id) on delete cascade,
    from_status varchar(16),
    to_status   varchar(16)  not null,
    changed_by  varchar(255) not null,
    changed_at  timestamptz  not null
);

create index idx_report_status_change_report on report_status_change (report_id);
