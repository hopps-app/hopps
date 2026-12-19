-- Hoppler: conversations with the AI assistant, their messages and the daily token budget.

create table conversation
(
    id               uuid primary key,
    channel          varchar(16)  not null check (channel in ('APP', 'WEBSITE')),
    contact          jsonb,
    user_sub         varchar(255),
    org_id           bigint,
    org_name         varchar(255),
    lang             varchar(8)   not null default 'de',
    created_at       timestamptz  not null,
    last_activity_at timestamptz  not null
);

create index idx_conversation_last_activity on conversation (last_activity_at);
create index idx_conversation_user_sub on conversation (user_sub);

create table chat_message
(
    id              bigserial primary key,
    conversation_id uuid         not null references conversation (id) on delete cascade,
    role            varchar(16)  not null check (role in ('USER', 'ASSISTANT')),
    content         text         not null,
    kind            varchar(16) check (kind in ('FAQ', 'EXPLAIN', 'UNKNOWN')),
    faq_id          varchar(255),
    article_ids     varchar(1024),
    input_tokens    integer,
    output_tokens   integer,
    created_at      timestamptz  not null
);

create index idx_chat_message_conversation on chat_message (conversation_id, id);

create table token_usage_daily
(
    day           date         not null,
    channel       varchar(16)  not null,
    input_tokens  bigint       not null default 0,
    output_tokens bigint       not null default 0,
    requests      integer      not null default 0,
    primary key (day, channel)
);
