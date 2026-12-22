-- Hoppler: the anonymous statistic of what people ask. No link to a conversation or a person on purpose.

create table question_log
(
    id         bigserial primary key,
    channel    varchar(16)  not null check (channel in ('APP', 'WEBSITE')),
    topic      varchar(32)  not null,
    kind       varchar(16)  not null check (kind in ('FAQ', 'EXPLAIN', 'UNKNOWN')),
    faq_id     varchar(255),
    summary    varchar(255) not null,
    forwarded  boolean      not null default false,
    created_at timestamptz  not null
);

create index idx_question_log_topic_kind on question_log (topic, kind);
create index idx_question_log_created_at on question_log (created_at);
