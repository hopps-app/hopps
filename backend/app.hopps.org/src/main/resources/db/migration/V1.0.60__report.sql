-- Reports to the team (bug, feature request, complaint), their screenshots and history. They come from the app, from
-- Hoppler and from the website; the chatbot service forwards the last two. Questions that Hoppler could not answer
-- stay in the chatbot service.
create table report
(
    id                uuid primary key,
    type              varchar(16)  not null check (type in ('BUG', 'FEATURE', 'COMPLAINT')),
    topic             varchar(32)  not null,
    title             varchar(255) not null,
    description       text         not null,
    status            varchar(16)  not null check (status in ('NEW', 'IN_PROGRESS', 'DONE')),
    source            varchar(16)  not null check (source in ('LOGIN', 'WEBSITE')),
    reporter_name     varchar(255),
    reporter_org_name varchar(255),
    -- the organization of a logged-in sender; kept as a name when the organization is deleted
    reporter_org_id   bigint references organization (id) on delete set null,
    reporter_email    varchar(255),
    user_sub          varchar(255),
    -- the conversation of the chatbot service the draft came from; a plain id, the chatbot may have deleted it
    conversation_id   uuid,
    client_meta       jsonb,
    created_at        timestamptz  not null,
    updated_at        timestamptz  not null,
    done_at           timestamptz
);

create index idx_report_type_topic on report (type, topic);
create index idx_report_status on report (status);
create index idx_report_created_at on report (created_at);
create index idx_report_done_at on report (done_at);
create index idx_report_user_sub on report (user_sub, created_at desc);
create index idx_report_org on report (reporter_org_id);

create table report_attachment
(
    id           uuid primary key,
    -- null until the report is written; the screenshots belong to the person first
    report_id    uuid references report (id) on delete cascade,
    -- the conversation of the chatbot service for screenshots that came with a draft, null for the plain form
    conversation_id uuid,
    storage_key  varchar(255) not null,
    content_type varchar(64)  not null,
    size_bytes   bigint       not null,
    width        int          not null,
    height       int          not null,
    -- the user sub, or the conversation id for an anonymous upload
    uploaded_by  varchar(255) not null,
    created_at   timestamptz  not null
);

create index idx_report_attachment_report on report_attachment (report_id);
create index idx_report_attachment_conversation on report_attachment (conversation_id);
create index idx_report_attachment_uploader on report_attachment (uploaded_by) where report_id is null;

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
