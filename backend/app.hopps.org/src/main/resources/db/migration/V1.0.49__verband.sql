-- Associations (Verbände): an association groups organizations and further associations below it (parent_id). Its
-- managers act as owners in every organization below it and below all of its sub-associations, without being members
-- there. An organization belongs to at most one association.
create sequence verband_seq start with 1 increment by 50;
create sequence verband_manager_seq start with 1 increment by 50;

create table verband (
    id         bigint       not null primary key,
    name       varchar(255) not null,
    slug       varchar(255) not null,
    parent_id  bigint references verband,
    created_at timestamptz  not null default now(),
    deleted_at timestamptz,
    constraint uk_verband_slug unique (slug)
);

create index idx_verband_parent on verband (parent_id);

-- A person who manages an association. Like a membership, the appointment carries an invitation status and the name the
-- person was invited under. Deleting the person takes their appointments with them.
create table verband_manager (
    id                    bigint       not null primary key,
    verband_id            bigint       not null references verband,
    member_id             bigint       not null references member on delete cascade,
    status                varchar(32)  not null default 'ACTIVE',
    invited_first_name    varchar(255),
    invited_last_name     varchar(255),
    created_by_invitation boolean      not null default false,
    constraint uk_verband_manager unique (verband_id, member_id)
);

create index idx_verband_manager_member on verband_manager (member_id);

alter table organization
    add column verband_id bigint references verband;

create index idx_organization_verband on organization (verband_id);
