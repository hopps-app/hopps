-- Category groups an association presets for every organization below it. The association keeps the group as a
-- template (verband_category_group); each organization below holds a copy (category_group with preset_source VERBAND
-- and the template's source_key), whose values point at the template values they were copied from
-- (category_group_value.source_value_id). Every change to a template is synced into all copies.
create sequence verband_category_group_seq start with 1 increment by 50;
create sequence verband_category_value_seq start with 1 increment by 50;

create table verband_category_group (
    id             bigint       not null primary key,
    verband_id     bigint       not null references verband,
    name           varchar(255) not null,
    required       boolean      not null default false,
    extension_rule varchar(16)  not null default 'FREE',
    source_key     varchar(64)  not null,
    created_at     timestamptz  not null default now(),
    updated_at     timestamptz  not null default now(),
    constraint uk_verband_category_group_source_key unique (source_key),
    constraint ck_verband_category_group_extension_rule check (extension_rule in ('NONE', 'CHILDREN_ONLY', 'FREE'))
);

create index idx_verband_category_group_verband on verband_category_group (verband_id);

-- The values of a template. A sub-association may add values to a template of an association above it (within the
-- template's rule); verband_id says who added a value, and only the organizations below that association get it. A
-- withdrawn value stays as a tombstone: organizations created later do not get it, and its text stays taken. The text
-- is unique per template across all associations, as it is per group in an organization.
create table verband_category_value (
    id         bigint      not null primary key,
    group_id   bigint      not null references verband_category_group on delete cascade,
    verband_id bigint      not null references verband,
    value      text        not null,
    parent_id  bigint references verband_category_value on delete cascade,
    bookable   boolean     not null default true,
    sort_index integer     not null default 0,
    withdrawn  boolean     not null default false,
    constraint uk_verband_category_value unique (group_id, value)
);

create index idx_verband_category_value_parent on verband_category_value (parent_id);

-- A stricter extension rule a sub-association sets on a template from above, for the organizations below it. The rule
-- only ever gets stricter downwards: what applies is the strictest along the way from the template's association.
create table verband_category_group_rule (
    group_id       bigint      not null references verband_category_group on delete cascade,
    verband_id     bigint      not null references verband,
    extension_rule varchar(16) not null,
    constraint pk_verband_category_group_rule primary key (group_id, verband_id),
    constraint ck_verband_category_group_rule check (extension_rule in ('NONE', 'CHILDREN_ONLY', 'FREE'))
);

-- The template value an organization's value was copied from; only ever set on a preset value.
alter table category_group_value
    add column source_value_id bigint references verband_category_value on delete set null,
    add constraint ck_category_group_value_source_is_preset check (source_value_id is null or preset);

create index idx_category_group_value_source on category_group_value (source_value_id);
create index idx_category_group_preset_source on category_group (organization_id, preset_source);
